package br.com.medilink.security;

import br.com.medilink.config.RateLimitProperties;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Limite de tentativas de login por IP (janela deslizante em memória). Complementa o bloqueio por conta (5 falhas →
 * 15 min): aquele protege uma conta; este contém força bruta distribuída entre vários e-mails a partir de um mesmo IP.
 * Com mais de uma instância do backend o limite é por instância — para conter abuso basta; um limitador distribuído
 * fica para quando houver réplicas.
 */
@Component
public class LimiteDeLoginPorIp {

	/** Acima deste número de IPs distintos em memória, varre e descarta os já expirados (defesa contra rotação de IP). */
	private static final int CAP_IPS = 50_000;

	private final Map<String, Deque<Long>> janelas = new ConcurrentHashMap<>();
	private final Clock clock;
	private final RateLimitProperties props;

	public LimiteDeLoginPorIp(Clock clock, RateLimitProperties props) {
		this.clock = clock;
		this.props = props;
	}

	/** @return {@code true} se a tentativa cabe no limite (e já a registra); {@code false} para responder 429. */
	public boolean permitir(String ip) {
		long agora = clock.millis();
		long janelaMs = props.janela().toMillis();
		if (janelas.size() > CAP_IPS) {
			descartarExpirados(agora, janelaMs);
		}
		Deque<Long> fila = janelas.computeIfAbsent(ip, k -> new ArrayDeque<>());
		synchronized (fila) {
			while (!fila.isEmpty() && fila.peekFirst() <= agora - janelaMs) {
				fila.pollFirst();
			}
			if (fila.size() >= props.tentativas()) {
				return false;
			}
			fila.addLast(agora);
			return true;
		}
	}

	/** Segundos a sugerir no cabeçalho {@code Retry-After}. */
	public long retryAfterSegundos() {
		return Math.max(1, props.janela().toSeconds());
	}

	/**
	 * IP do cliente. Atrás de proxy reverso, ligue {@code medilink.rate-limit.confiar-forwarded-for} e garanta que o
	 * proxy sobrescreve o cabeçalho; sem isso, o cliente poderia forjá-lo.
	 */
	public String ipDoCliente(HttpServletRequest req) {
		if (props.confiarForwardedFor()) {
			String xff = req.getHeader("X-Forwarded-For");
			if (xff != null && !xff.isBlank()) {
				int virgula = xff.indexOf(',');
				String primeiro = (virgula >= 0 ? xff.substring(0, virgula) : xff).strip();
				if (!primeiro.isEmpty()) {
					return primeiro;
				}
			}
		}
		return req.getRemoteAddr();
	}

	private void descartarExpirados(long agora, long janelaMs) {
		janelas.forEach((ip, fila) -> {
			synchronized (fila) {
				while (!fila.isEmpty() && fila.peekFirst() <= agora - janelaMs) {
					fila.pollFirst();
				}
				if (fila.isEmpty()) {
					janelas.remove(ip, fila);
				}
			}
		});
	}
}
