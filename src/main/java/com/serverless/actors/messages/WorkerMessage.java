package com.serverless.actors.messages;

import akka.actor.typed.ActorRef;
import com.serverless.actors.model.TaskRequest;
import com.serverless.actors.model.TaskResponse;

/**
 * Mensajes que pueden ser procesados por los actores Worker.
 * Implementa el patrón de mensajes inmutables de Akka.
 */
public interface WorkerMessage {
    
    /**
     * Mensaje para procesar una tarea específica.
     * Incluye la referencia del actor que debe recibir la respuesta.
     */
    final class ProcessTask implements WorkerMessage {
        public final TaskRequest task;
        public final ActorRef<TaskResponse> replyTo;

        public ProcessTask(TaskRequest task, ActorRef<TaskResponse> replyTo) {
            this.task = task;
            this.replyTo = replyTo;
        }

        @Override
        public String toString() {
            return "ProcessTask{" +
                    "task=" + task +
                    ", replyTo=" + replyTo +
                    '}';
        }
    }

    /**
     * Mensaje interno para indicar que el worker está inactivo y listo para trabajo.
     */
    final class WorkerReady implements WorkerMessage {
        public static final WorkerReady INSTANCE = new WorkerReady();
        
        private WorkerReady() {}

        @Override
        public String toString() {
            return "WorkerReady{}";
        }
    }

    /**
     * Mensaje para simular un fallo en el worker (para testing de tolerancia a fallos).
     */
    final class SimulateFailure implements WorkerMessage {
        public final String reason;

        public SimulateFailure(String reason) {
            this.reason = reason;
        }

        @Override
        public String toString() {
            return "SimulateFailure{" +
                    "reason='" + reason + '\'' +
                    '}';
        }
    }
} 