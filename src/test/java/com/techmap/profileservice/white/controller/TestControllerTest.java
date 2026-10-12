package com.techmap.profileservice.white.controller;

import com.techmap.profileservice.exception.ErrorCode;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Slf4j
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public class TestControllerTest
{

    @Autowired
    private MockMvc mockMvc;


    private String message;

    @Test
    /*
    * Test valid test controller
    * With input: Hello Test -> Output: Hello Test
    * */
    void testController_Valid() throws Exception
    {
//        Given
        message = "Hello world";
//        When and then
        mockMvc.perform(MockMvcRequestBuilders.get("/test/"+message)).
                andExpect(status().isOk()).
                andExpect(jsonPath("$.message").value(message));;
    }
    @Test
        /*
         * Test valid test controller
         * With input: Hello Test -> Output: Hello Test
         * */
    void testController_InValid() throws Exception
    {
//        Given
        message = "abcd";
//        when
        mockMvc.perform(MockMvcRequestBuilders.get("/test/"+message)).
                andExpect(status().isBadRequest()).
                andExpect(jsonPath("$.code").value(ErrorCode.TEST_LENGTH_MESSAGE_INVALID.getCode())).
                andExpect(jsonPath("$.message").value(ErrorCode.TEST_LENGTH_MESSAGE_INVALID.getMessage()));
    }
}
