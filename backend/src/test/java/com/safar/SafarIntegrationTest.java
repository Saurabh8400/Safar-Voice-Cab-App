package com.safar;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class SafarIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void fullRideBookingCabManagementAndPaymentGatewayFlow() throws Exception {
        // 1. Login seeded customer & seeded driver & seeded admin
        String customerToken = loginAndGetToken("customer@safar.com", "password123");
        String driverToken = loginAndGetToken("driver@safar.com", "password123");
        String adminToken = loginAndGetToken("admin@safar.com", "password123");

        // 2. Admin adds a new cab and removes it cleanly
        String createCabJson = """
                {
                  "plateNumber": "KA-99-TEST-11",
                  "make": "Honda",
                  "model": "City",
                  "color": "Silver",
                  "category": "SEDAN",
                  "capacity": 4
                }
                """;
        MvcResult cabRes = mockMvc.perform(post("/api/cabs")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createCabJson))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.plateNumber").value("KA-99-TEST-11"))
                .andReturn();
        long newCabId = objectMapper.readTree(cabRes.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(delete("/api/cabs/" + newCabId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        // 3. Customer estimates fare with promo code WELCOME50
        String estimateJson = """
                {
                  "pickupLat": 12.9756,
                  "pickupLng": 77.6066,
                  "dropLat": 12.9352,
                  "dropLng": 77.6245,
                  "promoCode": "WELCOME50"
                }
                """;
        mockMvc.perform(post("/api/rides/estimate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(estimateJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.appliedPromoCode").value("WELCOME50"))
                .andExpect(jsonPath("$.categories.length()").value(5));

        // 4. Customer books a SEDAN ride with UPI
        String bookJson = """
                {
                  "pickupAddress": "MG Road Metro",
                  "pickupLat": 12.9756,
                  "pickupLng": 77.6066,
                  "dropAddress": "Koramangala 4th Block",
                  "dropLat": 12.9352,
                  "dropLng": 77.6245,
                  "cabCategory": "SEDAN",
                  "paymentMethod": "UPI",
                  "promoCode": "WELCOME50"
                }
                """;
        MvcResult rideRes = mockMvc.perform(post("/api/rides")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookJson))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRIVER_ASSIGNED"))
                .andReturn();

        JsonNode rideNode = objectMapper.readTree(rideRes.getResponse().getContentAsString());
        long rideId = rideNode.get("id").asLong();
        String otp = rideNode.get("rideOtp").asText();
        assertThat(otp).hasSize(4);

        // 5. Driver updates live location and marks arriving
        String locJson = String.format("""
                {"lat": 12.9750, "lng": 77.6060, "rideId": %d}
                """, rideId);
        mockMvc.perform(post("/api/drivers/location")
                        .header("Authorization", "Bearer " + driverToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(locJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rideId").value(rideId));

        mockMvc.perform(post("/api/rides/" + rideId + "/arriving")
                        .header("Authorization", "Bearer " + driverToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ARRIVING"));

        // 6. Wrong OTP fails, valid OTP starts the ride
        mockMvc.perform(post("/api/rides/" + rideId + "/start")
                        .header("Authorization", "Bearer " + driverToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"otp\": \"0000\"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/rides/" + rideId + "/start")
                        .header("Authorization", "Bearer " + driverToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"otp\": \"" + otp + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"));

        // 7. Customer pays via Payment Gateway (UPI order + verify)
        String orderJson = String.format("""
                {"rideId": %d, "method": "UPI", "amount": 100.00}
                """, rideId);
        MvcResult orderRes = mockMvc.perform(post("/api/payments/orders")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderJson))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andReturn();
        String gatewayOrderId = objectMapper.readTree(orderRes.getResponse().getContentAsString())
                .get("gatewayOrderId").asText();

        String verifyJson = String.format("""
                {"gatewayOrderId": "%s", "upiId": "aarav@okaxis", "simulateFailure": false}
                """, gatewayOrderId);
        mockMvc.perform(post("/api/payments/verify")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(verifyJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"));

        // 8. Driver completes ride & customer rates driver
        mockMvc.perform(post("/api/rides/" + rideId + "/complete")
                        .header("Authorization", "Bearer " + driverToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));

        mockMvc.perform(post("/api/rides/" + rideId + "/rate")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rating\": 5, \"feedback\": \"Great ride!\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rating").value(5));

        // 9. Wallet top-up & Admin dashboard check
        mockMvc.perform(post("/api/payments/wallet/topup")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\": 500.00, \"method\": \"UPI\", \"upiId\": \"aarav@okaxis\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(1750.00));

        mockMvc.perform(get("/api/admin/dashboard")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.completedRides").value(2));

        // 10. Verify SockJS / WebSocket endpoint and root Safar UI assets are active
        mockMvc.perform(get("/ws/info"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/assets/index-CICaPUyd.js"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/assets/index-KTclqyR8.css"))
                .andExpect(status().isOk());
    }

    @Test
    void walletBookingCancellationRefundAndDriverCabRegistrationFlow() throws Exception {
        // Register new driver
        String regDriverJson = """
                {
                  "fullName": "Kiran Driver",
                  "email": "kiran.driver@safar.com",
                  "phone": "+919900112233",
                  "password": "password123",
                  "role": "DRIVER",
                  "licenseNumber": "KA-09-DL-4321"
                }
                """;
        MvcResult drvRes = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(regDriverJson))
                .andExpect(status().isCreated())
                .andReturn();
        String newDriverToken = objectMapper.readTree(drvRes.getResponse().getContentAsString()).get("token").asText();

        // Driver adds own cab
        String addCabJson = """
                {
                  "plateNumber": "KA-09-NEW-888",
                  "make": "Tata",
                  "model": "Nexon EV",
                  "color": "Teal",
                  "category": "SUV",
                  "capacity": 5
                }
                """;
        MvcResult cabRes = mockMvc.perform(post("/api/cabs")
                        .header("Authorization", "Bearer " + newDriverToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(addCabJson))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.plateNumber").value("KA-09-NEW-888"))
                .andReturn();
        long driverCabId = objectMapper.readTree(cabRes.getResponse().getContentAsString()).get("id").asLong();

        // Driver cannot register a second active cab (One Active Cab Limit)
        String secondCabJson = """
                {
                  "plateNumber": "KA-09-NEW-999",
                  "make": "Maruti",
                  "model": "Ertiga",
                  "color": "White",
                  "category": "SUV",
                  "capacity": 6
                }
                """;
        mockMvc.perform(post("/api/cabs")
                        .header("Authorization", "Bearer " + newDriverToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(secondCabJson))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("One Active Cab Limit")));

        // Deactivating (MAINTENANCE) the first cab allows registering a new cab
        mockMvc.perform(put("/api/cabs/" + driverCabId)
                        .header("Authorization", "Bearer " + newDriverToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\": \"MAINTENANCE\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/cabs")
                        .header("Authorization", "Bearer " + newDriverToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(secondCabJson))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.plateNumber").value("KA-09-NEW-999"));

        // Register new customer (gets 500 welcome wallet bonus)
        String regCustJson = """
                {
                  "fullName": "Neha Customer",
                  "email": "neha@safar.com",
                  "phone": "+919900445566",
                  "password": "password123",
                  "role": "CUSTOMER"
                }
                """;
        MvcResult custRes = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(regCustJson))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.user.walletBalance").value(500.0))
                .andReturn();
        String newCustToken = objectMapper.readTree(custRes.getResponse().getContentAsString()).get("token").asText();

        // Book ride with WALLET
        String bookWalletRide = """
                {
                  "pickupAddress": "Cubbon Park",
                  "pickupLat": 12.9763,
                  "pickupLng": 77.5929,
                  "dropAddress": "MG Road",
                  "dropLat": 12.9756,
                  "dropLng": 77.6066,
                  "cabCategory": "MINI",
                  "paymentMethod": "WALLET"
                }
                """;
        MvcResult rideRes = mockMvc.perform(post("/api/rides")
                        .header("Authorization", "Bearer " + newCustToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookWalletRide))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.paymentStatus").value("SUCCESS"))
                .andReturn();
        long rideId = objectMapper.readTree(rideRes.getResponse().getContentAsString()).get("id").asLong();

        // Cancel ride -> should refund wallet back to 500.00
        mockMvc.perform(post("/api/rides/" + rideId + "/cancel")
                        .header("Authorization", "Bearer " + newCustToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\": \"Changed plans\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.paymentStatus").value("REFUNDED"));

        mockMvc.perform(get("/api/payments/wallet")
                        .header("Authorization", "Bearer " + newCustToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(500.0));
    }

    @Test
    void adminFullAuthorityOverDriversCustomersBookingsAndPromos() throws Exception {
        String adminToken = loginAndGetToken("admin@safar.com", "password123");

        // 1. Admin dashboard exposes customers, drivers, and recent payments
        MvcResult dashRes = mockMvc.perform(get("/api/admin/dashboard")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.customers.length()").isNotEmpty())
                .andExpect(jsonPath("$.drivers.length()").isNotEmpty())
                .andReturn();

        JsonNode dashNode = objectMapper.readTree(dashRes.getResponse().getContentAsString());
        long customerId = dashNode.get("customers").get(0).get("id").asLong();
        String customerEmail = dashNode.get("customers").get(0).get("email").asText();

        // 2. Admin creates and updates a driver
        String createDriverJson = """
                {
                  "fullName": "Amit AdminAdded",
                  "email": "amit.driver@safar.com",
                  "phone": "+919911223344",
                  "password": "password123",
                  "licenseNumber": "UP-32-DL-2026"
                }
                """;
        MvcResult drvCreateRes = mockMvc.perform(post("/api/admin/drivers")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createDriverJson))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.licenseNumber").value("UP-32-DL-2026"))
                .andReturn();
        long newDriverId = objectMapper.readTree(drvCreateRes.getResponse().getContentAsString()).get("driverId").asLong();
        long newDriverUserId = objectMapper.readTree(drvCreateRes.getResponse().getContentAsString()).get("userId").asLong();

        mockMvc.perform(patch("/api/admin/drivers/" + newDriverId + "/online")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.online").value(false));

        // 3. Admin adjusts customer wallet (credit & debit) & suspends/reactivates customer account
        mockMvc.perform(post("/api/admin/customers/" + customerId + "/wallet")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\": 250.00, \"type\": \"CREDIT\", \"reason\": \"Admin goodwill credit\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/admin/customers/" + customerId + "/wallet")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\": 250.00, \"type\": \"DEBIT\", \"reason\": \"Restore test balance\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(patch("/api/admin/users/" + customerId + "/status")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("{\"email\": \"%s\", \"password\": \"password123\"}", customerEmail)))
                .andExpect(status().isForbidden());

        // Reactivate customer & verify login works again
        mockMvc.perform(patch("/api/admin/users/" + customerId + "/status")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        loginAndGetToken(customerEmail, "password123");

        // 4. Admin creates and deletes a promo code, and deletes created test driver
        MvcResult promoRes = mockMvc.perform(post("/api/admin/promos")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\": \"ADMIN50\", \"discountPercent\": 30, \"maxDiscount\": 150.00, \"description\": \"Admin promo\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        long promoId = objectMapper.readTree(promoRes.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(delete("/api/admin/promos/" + promoId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        mockMvc.perform(delete("/api/admin/users/" + newDriverUserId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        // 5. Public Admin registration works directly without access code, and input validations reject invalid fields
        String invalidCustomerReg = """
                {
                  "fullName": "123",
                  "email": "not-an-email",
                  "phone": "12345",
                  "password": "123",
                  "role": "CUSTOMER"
                }
                """;
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidCustomerReg))
                .andExpect(status().isBadRequest());

        String invalidDriverDlReg = """
                {
                  "fullName": "Test Driver",
                  "email": "baddl.driver@safar.com",
                  "phone": "9876543219",
                  "password": "password123",
                  "role": "DRIVER",
                  "licenseNumber": "BAD"
                }
                """;
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidDriverDlReg))
                .andExpect(status().isBadRequest());

        String invalidCabJson = """
                {
                  "plateNumber": "BAD1",
                  "make": "Maruti",
                  "model": "Swift",
                  "color": "White",
                  "category": "MINI",
                  "capacity": 4
                }
                """;
        mockMvc.perform(post("/api/cabs")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidCabJson))
                .andExpect(status().isBadRequest());

        String validAdminReg = """
                {
                  "fullName": "Nisha Admin",
                  "email": "nisha.admin@safar.com",
                  "phone": "9911000002",
                  "password": "password123",
                  "role": "ADMIN"
                }
                """;
        MvcResult regAdminRes = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validAdminReg))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.user.role").value("ADMIN"))
                .andReturn();
        String newAdminToken = objectMapper.readTree(regAdminRes.getResponse().getContentAsString()).get("token").asText();
        long regAdminId = objectMapper.readTree(regAdminRes.getResponse().getContentAsString()).get("user").get("id").asLong();

        mockMvc.perform(get("/api/admin/admins")
                        .header("Authorization", "Bearer " + newAdminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").isNotEmpty());

        String createAdminJson = """
                {
                  "fullName": "Ritu SuperAdmin",
                  "email": "ritu.admin@safar.com",
                  "phone": "+919911000003",
                  "password": "password123"
                }
                """;
        MvcResult createdAdmRes = mockMvc.perform(post("/api/admin/admins")
                        .header("Authorization", "Bearer " + newAdminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createAdminJson))
                .andExpect(status().isCreated())
                .andReturn();
        long createdAdminId = objectMapper.readTree(createdAdmRes.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(delete("/api/admin/admins/" + createdAdminId)
                        .header("Authorization", "Bearer " + newAdminToken))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/admin/admins/" + regAdminId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
    }

    private String loginAndGetToken(String email, String password) throws Exception {
        String body = String.format("{\"email\": \"%s\", \"password\": \"%s\"}", email, password);
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("token").asText();
    }
}
