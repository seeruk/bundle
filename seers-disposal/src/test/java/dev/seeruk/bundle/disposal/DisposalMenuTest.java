package dev.seeruk.bundle.disposal;

import dev.seeruk.bundle.text.TextTemplate;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class DisposalMenuTest {
    private static DisposalConfig.Messages messages;

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        messages = new DisposalConfig.Messages(
            TextTemplate.parse("Disposed: ${count}"),
            TextTemplate.parse("Spectating")
        );
    }

    @Nested
    class DisposedMessage {
        @Test
        void shouldFillInTheCount() {
            final var message = DisposalMenu.disposedMessage(2, messages);

            assertEquals("Disposed: 2", message.getString());
        }
    }
}
