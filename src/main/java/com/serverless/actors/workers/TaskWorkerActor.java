package com.serverless.actors.workers;

import akka.actor.typed.Behavior;
import akka.actor.typed.javadsl.AbstractBehavior;
import akka.actor.typed.javadsl.ActorContext;
import akka.actor.typed.javadsl.Behaviors;
import akka.actor.typed.javadsl.Receive;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.serverless.actors.messages.WorkerMessage;
import com.serverless.actors.model.TaskRequest;
import com.serverless.actors.model.TaskResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Actor Worker que procesa tareas específicas.
 * Implementa tolerancia a fallos y puede simular errores para testing.
 * 
 * Tipos de tareas soportadas:
 * - "sum": Suma de números en un array
 * - "stringProcess": Procesamiento y transformación de strings
 */
public class TaskWorkerActor extends AbstractBehavior<WorkerMessage> {
    
    private final Logger logger = LoggerFactory.getLogger(TaskWorkerActor.class);
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final String workerId;
    private int tasksProcessed = 0;

    public static Behavior<WorkerMessage> create(String workerId) {
        return Behaviors.setup(context -> new TaskWorkerActor(context, workerId));
    }

    private TaskWorkerActor(ActorContext<WorkerMessage> context, String workerId) {
        super(context);
        this.workerId = workerId;
        logger.info("TaskWorker {} iniciado en ruta: {}", workerId, context.getSelf().path());
    }

    @Override
    public Receive<WorkerMessage> createReceive() {
        return newReceiveBuilder()
                .onMessage(WorkerMessage.ProcessTask.class, this::onProcessTask)
                .onMessage(WorkerMessage.SimulateFailure.class, this::onSimulateFailure)
                .onMessage(WorkerMessage.WorkerReady.class, this::onWorkerReady)
                .build();
    }

    /**
     * Procesa una tarea específica y envía la respuesta al actor solicitante.
     */
    private Behavior<WorkerMessage> onProcessTask(WorkerMessage.ProcessTask message) {
        long startTime = System.currentTimeMillis();
        String actorPath = getContext().getSelf().path().toString();
        
        logger.info("Worker {} procesando tarea: {}", workerId, message.task.getTaskId());

        try {
            // Simular fallo intencionalmente si está configurado
            if (message.task.isShouldFail()) {
                throw new RuntimeException("Fallo simulado para testing de tolerancia a fallos");
            }

            // Procesar la tarea según su tipo
            Object result = processTaskByType(message.task);
            
            // Simular tiempo de procesamiento variable
            Thread.sleep(ThreadLocalRandom.current().nextInt(100, 500));
            
            long processingTime = System.currentTimeMillis() - startTime;
            tasksProcessed++;
            
            TaskResponse response = TaskResponse.success(
                message.task.getTaskId(), 
                result, 
                processingTime, 
                actorPath
            );
            
            message.replyTo.tell(response);
            logger.info("Worker {} completó tarea {} en {}ms", workerId, message.task.getTaskId(), processingTime);
            
        } catch (Exception e) {
            long processingTime = System.currentTimeMillis() - startTime;
            
            TaskResponse response = TaskResponse.failure(
                message.task.getTaskId(), 
                e.getMessage(), 
                processingTime, 
                actorPath
            );
            
            message.replyTo.tell(response);
            logger.error("Worker {} falló procesando tarea {}: {}", workerId, message.task.getTaskId(), e.getMessage());
            
            // Si es un fallo simulado, lanzar excepción para activar supervisión
            if (message.task.isShouldFail()) {
                throw new RuntimeException("Fallo simulado - reiniciar worker", e);
            }
        }

        return this;
    }

    /**
     * Procesa la tarea según su tipo específico.
     */
    private Object processTaskByType(TaskRequest task) throws Exception {
        switch (task.getTaskType()) {
            case "sum":
                return processSumTask(task.getData());
            case "stringProcess":
                return processStringTask(task.getData());
            default:
                throw new IllegalArgumentException("Tipo de tarea no soportado: " + task.getTaskType());
        }
    }

    /**
     * Procesa una tarea de suma de números.
     */
    @SuppressWarnings("unchecked")
    private Double processSumTask(Object data) throws Exception {
        if (data instanceof List) {
            List<Number> numbers = (List<Number>) data;
            return numbers.stream()
                    .mapToDouble(Number::doubleValue)
                    .sum();
        } else {
            // Convertir desde JSON si es necesario
            List<Number> numbers = objectMapper.convertValue(data, 
                objectMapper.getTypeFactory().constructCollectionType(List.class, Number.class));
            return numbers.stream()
                    .mapToDouble(Number::doubleValue)
                    .sum();
        }
    }

    /**
     * Procesa una tarea de transformación de string.
     */
    private String processStringTask(Object data) {
        String input = data.toString();
        
        // Realizar varias transformaciones del string
        String result = input
                .trim()
                .toUpperCase()
                .replaceAll("\\s+", "_")
                .replaceAll("[^A-Z0-9_]", "");
        
        // Agregar metadata del procesamiento
        return String.format("PROCESSED[%s]_LENGTH[%d]_WORKER[%s]_TASKS[%d]", 
                result, result.length(), workerId, tasksProcessed + 1);
    }

    /**
     * Maneja mensajes de fallo simulado para testing.
     */
    private Behavior<WorkerMessage> onSimulateFailure(WorkerMessage.SimulateFailure message) {
        logger.warn("Worker {} simulando fallo: {}", workerId, message.reason);
        throw new RuntimeException("Fallo simulado: " + message.reason);
    }

    /**
     * Maneja mensaje de worker listo (actualmente no hace nada específico).
     */
    private Behavior<WorkerMessage> onWorkerReady(WorkerMessage.WorkerReady message) {
        logger.debug("Worker {} está listo para trabajar", workerId);
        return this;
    }
} 