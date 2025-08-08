package com.serverless.actors.messages;

import akka.actor.typed.ActorRef;
import com.serverless.actors.model.TaskRequest;
import com.serverless.actors.model.TaskResponse;

/**
 * Mensajes que pueden ser procesados por el actor Supervisor.
 * El supervisor coordina el trabajo entre múltiples workers.
 */
public interface SupervisorMessage {
    
    /**
     * Mensaje para asignar una nueva tarea a un worker disponible.
     */
    final class AssignTask implements SupervisorMessage {
        public final TaskRequest task;
        public final ActorRef<TaskResponse> replyTo;

        public AssignTask(TaskRequest task, ActorRef<TaskResponse> replyTo) {
            this.task = task;
            this.replyTo = replyTo;
        }

        @Override
        public String toString() {
            return "AssignTask{" +
                    "task=" + task +
                    ", replyTo=" + replyTo +
                    '}';
        }
    }

    /**
     * Mensaje para notificar que un worker ha completado una tarea.
     */
    final class TaskCompleted implements SupervisorMessage {
        public final ActorRef<WorkerMessage> worker;
        public final TaskResponse response;

        public TaskCompleted(ActorRef<WorkerMessage> worker, TaskResponse response) {
            this.worker = worker;
            this.response = response;
        }

        @Override
        public String toString() {
            return "TaskCompleted{" +
                    "worker=" + worker +
                    ", response=" + response +
                    '}';
        }
    }

    /**
     * Mensaje para registrar un nuevo worker en el supervisor.
     */
    final class RegisterWorker implements SupervisorMessage {
        public final ActorRef<WorkerMessage> worker;

        public RegisterWorker(ActorRef<WorkerMessage> worker) {
            this.worker = worker;
        }

        @Override
        public String toString() {
            return "RegisterWorker{" +
                    "worker=" + worker +
                    '}';
        }
    }

    /**
     * Mensaje para obtener estadísticas del supervisor.
     */
    final class GetStats implements SupervisorMessage {
        public final ActorRef<SupervisorStats> replyTo;

        public GetStats(ActorRef<SupervisorStats> replyTo) {
            this.replyTo = replyTo;
        }

        @Override
        public String toString() {
            return "GetStats{" +
                    "replyTo=" + replyTo +
                    '}';
        }
    }

    /**
     * Mensaje con las estadísticas del supervisor.
     */
    final class SupervisorStats implements SupervisorMessage {
        public final int totalWorkers;
        public final int availableWorkers;
        public final int tasksProcessed;
        public final int failedTasks;

        public SupervisorStats(int totalWorkers, int availableWorkers, int tasksProcessed, int failedTasks) {
            this.totalWorkers = totalWorkers;
            this.availableWorkers = availableWorkers;
            this.tasksProcessed = tasksProcessed;
            this.failedTasks = failedTasks;
        }

        @Override
        public String toString() {
            return "SupervisorStats{" +
                    "totalWorkers=" + totalWorkers +
                    ", availableWorkers=" + availableWorkers +
                    ", tasksProcessed=" + tasksProcessed +
                    ", failedTasks=" + failedTasks +
                    '}';
        }
    }
} 