package com.serverless.actors.supervisor;

import akka.actor.typed.ActorRef;
import akka.actor.typed.Behavior;
import akka.actor.typed.SupervisorStrategy;
import akka.actor.typed.javadsl.AbstractBehavior;
import akka.actor.typed.javadsl.ActorContext;
import akka.actor.typed.javadsl.Behaviors;
import akka.actor.typed.javadsl.Receive;
import com.serverless.actors.messages.SupervisorMessage;
import com.serverless.actors.messages.WorkerMessage;
import com.serverless.actors.model.TaskResponse;
import com.serverless.actors.workers.TaskWorkerActor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.util.*;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Actor Supervisor que gestiona un pool de workers con tolerancia a fallos.
 * Implementa el patrón de supervisión de Akka con estrategias de reinicio.
 * 
 * Características:
 * - Pool dinámico de workers
 * - Reinicio automático de workers que fallan
 * - Distribución de carga round-robin
 * - Estadísticas de procesamiento
 */
public class TaskSupervisorActor extends AbstractBehavior<SupervisorMessage> {
    
    private final Logger logger = LoggerFactory.getLogger(TaskSupervisorActor.class);
    
    // Configuración del pool de workers
    private final int maxWorkers;
    private final List<ActorRef<WorkerMessage>> allWorkers;
    private final Queue<ActorRef<WorkerMessage>> availableWorkers;
    private final Queue<PendingTask> pendingTasks;
    
    // Estadísticas
    private int tasksProcessed = 0;
    private int failedTasks = 0;
    private int workersRestarted = 0;

    public static Behavior<SupervisorMessage> create(int maxWorkers) {
        return Behaviors.setup(context -> new TaskSupervisorActor(context, maxWorkers));
    }

    private TaskSupervisorActor(ActorContext<SupervisorMessage> context, int maxWorkers) {
        super(context);
        this.maxWorkers = maxWorkers;
        this.allWorkers = new ArrayList<>();
        this.availableWorkers = new ConcurrentLinkedQueue<>();
        this.pendingTasks = new ConcurrentLinkedQueue<>();
        
        // Crear pool inicial de workers
        initializeWorkerPool();
        
        logger.info("TaskSupervisor iniciado con {} workers en ruta: {}", 
                   maxWorkers, context.getSelf().path());
    }

    @Override
    public Receive<SupervisorMessage> createReceive() {
        return newReceiveBuilder()
                .onMessage(SupervisorMessage.AssignTask.class, this::onAssignTask)
                .onMessage(SupervisorMessage.TaskCompleted.class, this::onTaskCompleted)
                .onMessage(SupervisorMessage.RegisterWorker.class, this::onRegisterWorker)
                .onMessage(SupervisorMessage.GetStats.class, this::onGetStats)
                .build();
    }

    /**
     * Inicializa el pool de workers con supervisión.
     */
    private void initializeWorkerPool() {
        for (int i = 0; i < maxWorkers; i++) {
            createWorker(i);
        }
    }

    /**
     * Crea un nuevo worker con estrategia de supervisión.
     */
    private void createWorker(int workerId) {
        String workerName = "worker-" + workerId;
        
        // Configurar estrategia de supervisión: reiniciar en caso de fallo
        Behavior<WorkerMessage> workerBehavior = Behaviors.supervise(TaskWorkerActor.create(workerName))
                .onFailure(Exception.class, SupervisorStrategy.restart()
                        .withLimit(3, Duration.ofMinutes(1)) // Máximo 3 reinicios por minuto
                        .withLoggingEnabled(true));

        ActorRef<WorkerMessage> worker = getContext().spawn(workerBehavior, workerName);
        
        allWorkers.add(worker);
        availableWorkers.offer(worker);
        
        logger.info("Worker {} creado y agregado al pool", workerName);
    }

    /**
     * Asigna una tarea a un worker disponible o la encola si no hay workers libres.
     */
    private Behavior<SupervisorMessage> onAssignTask(SupervisorMessage.AssignTask message) {
        logger.info("Supervisor recibió tarea: {}", message.task.getTaskId());
        
        ActorRef<WorkerMessage> worker = availableWorkers.poll();
        
        if (worker != null) {
            // Hay worker disponible, asignar tarea inmediatamente
            assignTaskToWorker(worker, message);
            logger.info("Tarea {} asignada a worker disponible", message.task.getTaskId());
        } else {
            // No hay workers disponibles, encolar tarea
            pendingTasks.offer(new PendingTask(message.task, message.replyTo));
            logger.info("Tarea {} encolada (no hay workers disponibles)", message.task.getTaskId());
        }
        
        return this;
    }

    /**
     * Asigna una tarea específica a un worker.
     */
    private void assignTaskToWorker(ActorRef<WorkerMessage> worker, SupervisorMessage.AssignTask message) {
        // Crear un adapter para recibir la respuesta del worker
        ActorRef<TaskResponse> responseAdapter = getContext().messageAdapter(
            TaskResponse.class, 
            response -> new SupervisorMessage.TaskCompleted(worker, response)
        );
        
        // Enviar tarea al worker
        worker.tell(new WorkerMessage.ProcessTask(message.task, responseAdapter));
    }

    /**
     * Maneja la compleción de una tarea por parte de un worker.
     */
    private Behavior<SupervisorMessage> onTaskCompleted(SupervisorMessage.TaskCompleted message) {
        // Actualizar estadísticas
        tasksProcessed++;
        if (!message.response.isSuccess()) {
            failedTasks++;
        }
        
        logger.info("Tarea {} completada por worker. Éxito: {}", 
                   message.response.getTaskId(), message.response.isSuccess());
        
        // Worker está libre, devolverlo al pool
        availableWorkers.offer(message.worker);
        
        // Procesar tareas pendientes si las hay
        PendingTask pendingTask = pendingTasks.poll();
        if (pendingTask != null) {
            SupervisorMessage.AssignTask assignTask = new SupervisorMessage.AssignTask(
                pendingTask.task, pendingTask.replyTo);
            assignTaskToWorker(message.worker, assignTask);
            logger.info("Tarea pendiente {} asignada a worker liberado", pendingTask.task.getTaskId());
        }
        
        return this;
    }

    /**
     * Registra un nuevo worker en el supervisor (para expansión dinámica).
     */
    private Behavior<SupervisorMessage> onRegisterWorker(SupervisorMessage.RegisterWorker message) {
        if (!allWorkers.contains(message.worker)) {
            allWorkers.add(message.worker);
            availableWorkers.offer(message.worker);
            logger.info("Nuevo worker registrado: {}", message.worker.path());
        }
        return this;
    }

    /**
     * Devuelve estadísticas del supervisor.
     */
    private Behavior<SupervisorMessage> onGetStats(SupervisorMessage.GetStats message) {
        SupervisorMessage.SupervisorStats stats = new SupervisorMessage.SupervisorStats(
            allWorkers.size(),
            availableWorkers.size(),
            tasksProcessed,
            failedTasks
        );
        
        message.replyTo.tell(stats);
        logger.info("Estadísticas enviadas: {}", stats);
        return this;
    }

    /**
     * Clase interna para representar tareas pendientes.
     */
    private static class PendingTask {
        public final com.serverless.actors.model.TaskRequest task;
        public final ActorRef<TaskResponse> replyTo;

        public PendingTask(com.serverless.actors.model.TaskRequest task, ActorRef<TaskResponse> replyTo) {
            this.task = task;
            this.replyTo = replyTo;
        }
    }
} 