package br.com.medilink.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Limita por IP as tentativas de login (POST em {@code /api/admin/login} e {@code /api/medico/login}), antes de
 * qualquer verificação de senha. Responde 429 + {@code Retry-After} ao exceder. Contém força bruta distribuída entre
 * vários e-mails a partir de um mesmo IP; o bloqueio por conta (5 falhas → 15 min) continua valendo por conta.
 */
@Component
public class RateLimitLoginFiltro extends OncePerRequestFilter {

	private final LimiteDeLoginPorIp limite;

	public RateLimitLoginFiltro(LimiteDeLoginPorIp limite) {
		this.limite = limite;
	}

	@Override
	protected boolean shouldNotFilter(HttpServletRequest r) {
		if (!HttpMethod.POST.matches(r.getMethod())) {
			return true;
		}
		String p = r.getRequestURI();
		return !(p.equals("/api/admin/login") || p.equals("/api/medico/login"));
	}

	@Override
	protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain) throws ServletException, IOException {
		if (!limite.permitir(limite.ipDoCliente(req))) {
			res.setStatus(429);
			res.setHeader("Retry-After", Long.toString(limite.retryAfterSegundos()));
			return;
		}
		chain.doFilter(req, res);
	}
}
