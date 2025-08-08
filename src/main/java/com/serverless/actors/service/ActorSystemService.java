package com.serverless.actors.service;

import akka.actor.typed.ActorRef;
import akka.actor.typed.ActorSystem;
import akka.actor.typed.javadsl.AskPattern;
import com.serverless.actors.messages.SupervisorMessage;
import com.serverless.actors.model.TaskRequest;
import com.serverless.actors.model.TaskResponse;
import com.serverless.actors.supervisor.TaskSupervisorActor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.util.concurrent.CompletionStage;

/**
 * Servicio que gestiona el sistema de actores Akka y proporciona una interfaz
 * simplificada para el entorno serverless.
 * 
 * Características:
 * - Singleton para reutilización entre invocaciones Lambda
 * - Gestión del ciclo de vida del ActorSystem
 * - Interfaz asíncrona para procesamiento de tareas
 * - Manejo de timeouts y errores
 */
public class ActorSystemService {
    
    private static final Logger logger = LoggerFactory.getLogger(ActorSystemService.class);
    private static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(30);
    
    // Singleton instance
    private static volatile ActorSystemService instance;
    private static final Object lock = new Object();
    
    private final ActorSystem<SupervisorMessage> actorSystem;
    private final ActorRef<SupervisorMessage> supervisor;
    private final int workerCount;

    private ActorSystemService(int workerCount) {
        this.workerCount = workerCount;
        
        logger.info("Inicializando ActorSystem con {} workers", workerCount);
        
        // Crear el sistema de actores con el supervisor como actor raíz
        this.actorSystem = ActorSystem.create(
            TaskSupervisorActor.create(workerCount), 
            "ServerlessActorSystem"
        );
        
        this.supervisor = actorSystem;
        
        logger.info("ActorSystem inicializado exitosamente en ruta: {}", supervisor.path());
    }

    /**
     * Obtiene la instancia singleton del servicio.
     * Thread-safe usando double-checked locking.
     */
    public static ActorSystemService getInstance(int workerCount) {
        if (instance == null) {
            synchronized (lock) {
                if (instance == null) {
                    instance = new ActorSystemService(workerCount);
                }
            }
        }
        return instance;
    }

    /**
     * Obtiene la instancia singleton con configuración por defecto (3 workers).
     */
    public static ActorSystemService getInstance() {
        return getInstance(3);
    }

    /**
     * Procesa una tarea de forma asíncrona usando el sistema de actores.
     * 
     * @param taskRequest La tarea a procesar
     * @return CompletionStage con la respuesta de la tarea
     */
    public CompletionStage<TaskResponse> processTask(TaskRequest taskRequest) {
        logger.info("Procesando tarea: {} de tipo: {}", taskRequest.getTaskId(), taskRequest.getTaskType());
        
        return AskPattern.<SupervisorMessage, TaskResponse>ask(
            supervisor,
            replyTo -> new SupervisorMessage.AssignTask(taskRequest, replyTo),
            DEFAULT_TIMEOUT,
            actorSystem.scheduler()
        ).whenComplete((response, throwable) -> {
            if (throwable != null) {
                logger.error("Error procesando tarea {}: {}", taskRequest.getTaskId(), throwable.getMessage());
            } else {
                logger.info("Tarea {} procesada exitosamente", taskRequest.getTaskId());
            }
        });
    }

    /**
     * Procesa una tarea con timeout personalizado.
     */
    public CompletionStage<TaskResponse> processTask(TaskRequest taskRequest, Duration timeout) {
        logger.info("Procesando tarea: {} con timeout: {}", taskRequest.getTaskId(), timeout);
        
        return AskPattern.<SupervisorMessage, TaskResponse>ask(
            supervisor,
            replyTo -> new SupervisorMessage.AssignTask(taskRequest, replyTo),
            timeout,
            actorSystem.scheduler()
        );
    }

    /**
     * Obtiene estadísticas del supervisor.
     */
    public CompletionStage<SupervisorMessage.SupervisorStats> getStatistics() {
        return AskPattern.<SupervisorMessage, SupervisorMessage.SupervisorStats>ask(
            supervisor,
            SupervisorMessage.GetStats::new,
            DEFAULT_TIMEOUT,
            actorSystem.scheduler()
        );
    }

    /**
     * Verifica si el sistema de actores está funcionando correctamente.
     */
    public boolean isHealthy() {
        try {
            return actorSystem != null;
        } catch (Exception e) {
            logger.error("Error verificando salud del sistema: {}", e.getMessage());
            return false;
        }
    }

    /**
     * Obtiene información del sistema para debugging.
     */
    public String getSystemInfo() {
        return String.format("ActorSystem[name=%s, workers=%d]",
            actorSystem.name(),
            workerCount
        );
    }

    /**
     * Cierra el sistema de actores de forma ordenada.
     * Usado principalmente para testing o shutdown explícito.
     */
    public void shutdown() {
        logger.info("Iniciando shutdown del ActorSystem");
        try {
            actorSystem.terminate();
            logger.info("ActorSystem cerrado exitosamente");
            synchronized (lock) {
                instance = null;
            }
        } catch (Exception e) {
            logger.error("Error durante shutdown: {}", e.getMessage());
        }
    }

    /**
     * Fuerza el cierre del sistema de actores.
     */
    public void forceShutdown() {
        try {
            if (actorSystem != null) {
                actorSystem.terminate();
                logger.info("ActorSystem forzado a cerrar");
            }
        } catch (Exception e) {
            logger.error("Error durante force shutdown: {}", e.getMessage());
        } finally {
            synchronized (lock) {
                instance = null;
            }
        }
    }

    // Getters para acceso directo si es necesario
    public ActorSystem<SupervisorMessage> getActorSystem() {
        return actorSystem;
    }

    public ActorRef<SupervisorMessage> getSupervisor() {
        return supervisor;
    }
} 