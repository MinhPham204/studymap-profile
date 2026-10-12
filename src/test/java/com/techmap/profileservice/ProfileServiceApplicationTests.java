package com.techmap.profileservice;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest(classes = com.techmap.profileservice.ProfileServiceApplication.class)
@ActiveProfiles("test")
class ProfileServiceApplicationTests {
    @Test
    void contextLoads() {
    }

}
