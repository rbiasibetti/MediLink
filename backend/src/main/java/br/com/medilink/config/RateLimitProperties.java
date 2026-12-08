package br.com.medilink.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

/**
 * Limite de tentativas de login por IP. Complementa o bloqueio por conta (5 falhas → 15 min): aquele protege uma
 * conta, este contém força bruta distribuída entre vários e-mails a partir de um mesmo IP.
 *
 * <p>{@code confiarForwardedFor} só deve ser ligado quando a aplicação está atrás de um proxy reverso de confiança
 * que <em>sobrescreve</em> o cabeçalho {@code X-Forwarded-For}; caso contrário o cliente poderia forjá-lo e burlar o
 * limite. Desligado (padrão), vale o endereço da conexão ({@code getRemoteAddr}).
 */
@ConfigurationProperties(prefix = "medilink.rate-limit")
public record RateLimitProperties(
		@DefaultValue("10") int tentativas,
		@DefaultValue("1m") Duration janela,
		@DefaultValue("false") boolean confiarForwardedFor) {
}
