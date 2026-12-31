package com.civicfix.common.web;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.civicfix.IntegrationTest;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/** The documentation lists every address of the API, so only a developer's own copy shows it. */
class ApiDocsTest {

    @Nested
    @IntegrationTest
    class Normally {

        @Autowired MockMvc mvc;

        @Test
        void nobodySeesTheDocumentation() throws Exception {
            for (String path : new String[] {"/v3/api-docs", "/swagger-ui.html", "/swagger-ui/index.html"}) {
                mvc.perform(get(path)).andExpect(status().isUnauthorized());
                mvc.perform(get(path).with(jwt())).andExpect(status().isNotFound());
            }
        }
    }

    @Nested
    @IntegrationTest
    @ActiveProfiles("dev")
    class InDevelopment {

        @Autowired MockMvc mvc;

        @Test
        void theDocumentationListsTheApi() throws Exception {
            mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                    .andExpect(jsonPath("$.paths['/api/v1/reports'].post").exists())
                    .andExpect(jsonPath("$.components.securitySchemes.token.scheme").value("bearer"));
            mvc.perform(get("/swagger-ui.html")).andExpect(status().is3xxRedirection());
        }
    }
}
