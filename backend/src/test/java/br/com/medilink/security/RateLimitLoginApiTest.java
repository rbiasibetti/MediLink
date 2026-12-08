package br.com.medilink.security;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Limite de tentativas de login por IP: além da conta, contém força bruta distribuída a partir de um mesmo IP.
 * O estado do limite é em memória e por IP; como o contexto é compartilhado entre os métodos, cada teste usa um IP
 * próprio para ficar independente.
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {"medilink.rate-limit.tentativas=3", "medilink.rate-limit.janela=1m"})
class RateLimitLoginApiTest {

	@Autowired MockMvc mvc;

	private MockHttpServletRequestBuilder login(String path, String ip) {
		return post(path).with(r -> { r.setRemoteAddr(ip); return r; }).contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"ninguem@clinica.test\",\"senha\":\"senha-qualquer-123\"}");
	}

	@Test
	void medicoBloqueiaDepoisDoLimiteComRetryAfter() throws Exception {
		for (int i = 0; i < 3; i++) {
			mvc.perform(login("/api/medico/login", "203.0.113.10")).andExpect(status().isForbidden()); // credencial inválida, não 429
		}
		mvc.perform(login("/api/medico/login", "203.0.113.10"))
				.andExpect(status().isTooManyRequests())
				.andExpect(header().string("Retry-After", "60"));
	}

	@Test
	void adminTemContagemPorIpEBloqueia() throws Exception {
		for (int i = 0; i < 3; i++) {
			mvc.perform(login("/api/admin/login", "203.0.113.20")).andExpect(status().isForbidden());
		}
		mvc.perform(login("/api/admin/login", "203.0.113.20")).andExpect(status().isTooManyRequests());
	}

	@Test
	void ipDiferenteNaoHerdaOLimite() throws Exception {
		for (int i = 0; i < 3; i++) {
			mvc.perform(login("/api/medico/login", "203.0.113.30")).andExpect(status().isForbidden());
		}
		mvc.perform(login("/api/medico/login", "203.0.113.30")).andExpect(status().isTooManyRequests());
		// outro IP começa do zero
		mvc.perform(login("/api/medico/login", "203.0.113.31")).andExpect(status().isForbidden());
	}

	@Test
	void naoLimitaRotasQueNaoSaoLogin() throws Exception {
		for (int i = 0; i < 6; i++) {
			mvc.perform(get("/api/termo-consentimento").with(r -> { r.setRemoteAddr("203.0.113.40"); return r; }))
					.andExpect(status().isOk());
		}
	}
}
