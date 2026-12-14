package cl.ferreteria.shared.web;

import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Ejecuta una acción secundaria (por ejemplo, enviar un correo) recién cuando la transacción se
 * confirma. Así nunca se avisa al cliente de algo que finalmente no se guardó.
 * Si no hay transacción activa, se ejecuta de inmediato.
 */
public final class DespuesDeConfirmar {
    private DespuesDeConfirmar() {}

    public static void ejecutar(Runnable accion) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(
                    new TransactionSynchronization() {
                        @Override
                        public void afterCommit() {
                            accion.run();
                        }
                    });
        } else {
            accion.run();
        }
    }
}
