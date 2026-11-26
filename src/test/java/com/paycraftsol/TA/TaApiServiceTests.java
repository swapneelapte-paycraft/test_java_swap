package com.paycraftsol.TA;

import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TaApiServiceTests {
    private final TaApiService service = new TaApiService(
            new TaProperties("https://uat.example", "u", "k", "CreateToken", null, null, 30, true),
            new ObjectMapper());

    @Test
    void canonicalizesJsonWithAlphabeticalKeys() throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        assertEquals("{\"a\":1,\"b\":2}",
                service.canonicalJson(mapper.readTree("{\"b\":2,\"a\":1}")));
    }

    @Test
    void generatesSha512ForEmptyAndJsonBodies() {
        assertEquals("84e332e513f8e0c6add12737f9157591fb8c8ff33c366e403a9db81b19d796ca19e5018e58994a008cef991dc87afc59c3c3ee15e21dd17bbd3e58ada944aca5",
                service.generateHash("u", null, "k"));
        assertEquals("b0c32c3abefd6be21e110db5852a6a3f6bde6c1560bb772eee9bcf55f827e429eb2064ddbb4086f9e53538eaea93e63a417be9d16757969e090fbd6c98830ab4",
                service.generateHash("u", "{\"a\":1}", "k"));
    }
}
