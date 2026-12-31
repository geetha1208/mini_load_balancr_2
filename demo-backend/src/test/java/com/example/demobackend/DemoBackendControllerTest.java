package com.example.demobackend;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = "BACKEND_NAME=test-backend")
@AutoConfigureMockMvc
class DemoBackendControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void healthIdentifiesBackendInstance() throws Exception {
        mockMvc.perform(get("/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.backend").value("test-backend"));
    }

    @Test
    void echoesRoutedRequest() throws Exception {
        mockMvc.perform(post("/echo/item").queryParam("source", "proxy")
                        .contentType(MediaType.TEXT_PLAIN)
                        .content("payload"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.backend").value("test-backend"))
                .andExpect(jsonPath("$.method").value("POST"))
                .andExpect(jsonPath("$.path").value("/echo/item"))
                .andExpect(jsonPath("$.query").value("source=proxy"))
                .andExpect(jsonPath("$.body").value("payload"));
    }
}
