package com.serverless.actors.lambda;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.RequestHandler;
import com.amazonaws.services.lambda.runtime.events.APIGatewayProxyRequestEvent;
import com.amazonaws.services.lambda.runtime.events.APIGatewayProxyResponseEvent;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.serverless.actors.model.TaskRequest;
import com.serverless.actors.model.TaskResponse;
import com.serverless.actors.service.ActorSystemService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.TimeUnit;

/**
 * AWS Lambda Handler que expone el sistema de actores como una función serverless.
 * 
 * Endpoints soportados:
 * - POST /process - Procesa una tarea usando el sistema de actores
 * - GET /health - Verifica el estado del sistema
 * - GET /stats - Obtiene estadísticas del supervisor
 * 
 * Características:
 * - Manejo de errores robusto
 * - Timeouts configurables
 * - Logging detallado
 * - Respuestas JSON estructuradas
 */
public class ActorModelLambdaHandler implements RequestHandler<APIGatewayProxyRequestEvent, APIGatewayProxyResponseEvent> {
    
    private static final Logger logger = LoggerFactory.getLogger(ActorModelLambdaHandler.class);
    private static final ObjectMapper objectMapper = new ObjectMapper();
    private static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(25); // Timeout menor que Lambda (30s)

    @Override
    public APIGatewayProxyResponseEvent handleRequest(APIGatewayProxyRequestEvent input, Context context) {
        long startTime = System.currentTimeMillis();
        String requestId = context.getAwsRequestId();
        
        logger.info("Iniciando procesamiento de request: {} en ruta: {}", 
                   requestId, input.getPath());

        try {
            // Obtener instancia del servicio de actores
            ActorSystemService actorService = ActorSystemService.getInstance();
            
            // Verificar que el sistema esté saludable
            if (!actorService.isHealthy()) {
                return createErrorResponse(500, "Sistema de actores no disponible", requestId);
            }

            // Enrutar según el path y método HTTP
            String path = input.getPath();
            String method = input.getHttpMethod();
            
            switch (path) {
                case "/process":
                    if ("POST".equals(method)) {
                        return handleProcessTask(input, actorService, requestId);
                    }
                    break;
                case "/health":
                    if ("GET".equals(method)) {
                        return handleHealthCheck(actorService, requestId);
                    }
                    break;
                case "/stats":
                    if ("GET".equals(method)) {
                        return handleGetStats(actorService, requestId);
                    }
                    break;
                default:
                    return createErrorResponse(404, "Endpoint no encontrado: " + path, requestId);
            }
            
            return createErrorResponse(405, "Método no permitido: " + method + " en " + path, requestId);
            
        } catch (Exception e) {
            logger.error("Error procesando request {}: {}", requestId, e.getMessage(), e);
            return createErrorResponse(500, "Error interno del servidor: " + e.getMessage(), requestId);
        } finally {
            long duration = System.currentTimeMillis() - startTime;
            logger.info("Request {} completado en {}ms", requestId, duration);
        }
    }

    /**
     * Maneja el procesamiento de tareas.
     */
    private APIGatewayProxyResponseEvent handleProcessTask(
            APIGatewayProxyRequestEvent input, 
            ActorSystemService actorService,
            String requestId) {
        
        try {
            // Parsear el body de la request
            String body = input.getBody();
            if (body == null || body.trim().isEmpty()) {
                return createErrorResponse(400, "Body de la request vacío", requestId);
            }

            TaskRequest taskRequest = parseTaskRequest(body);
            if (taskRequest.getTaskId() == null) {
                taskRequest.setTaskId(UUID.randomUUID().toString());
            }

            logger.info("Procesando tarea: {} de tipo: {}", taskRequest.getTaskId(), taskRequest.getTaskType());

            // Procesar la tarea de forma asíncrona
            CompletionStage<TaskResponse> future = actorService.processTask(taskRequest, DEFAULT_TIMEOUT);
            
            // Esperar el resultado (blocking para Lambda)
            TaskResponse response = future.toCompletableFuture().get(25, TimeUnit.SECONDS);
            
            // Crear respuesta HTTP
            Map<String, Object> responseBody = new HashMap<>();
            responseBody.put("success", true);
            responseBody.put("requestId", requestId);
            responseBody.put("task", response);
            
            return createSuccessResponse(responseBody);
            
        } catch (Exception e) {
            logger.error("Error procesando tarea en request {}: {}", requestId, e.getMessage());
            return createErrorResponse(500, "Error procesando tarea: " + e.getMessage(), requestId);
        }
    }

    /**
     * Maneja el check de salud del sistema.
     */
    private APIGatewayProxyResponseEvent handleHealthCheck(
            ActorSystemService actorService,
            String requestId) {
        
        Map<String, Object> responseBody = new HashMap<>();
        responseBody.put("healthy", actorService.isHealthy());
        responseBody.put("systemInfo", actorService.getSystemInfo());
        responseBody.put("requestId", requestId);
        responseBody.put("timestamp", System.currentTimeMillis());
        
        return createSuccessResponse(responseBody);
    }

    /**
     * Maneja la obtención de estadísticas del supervisor.
     */
    private APIGatewayProxyResponseEvent handleGetStats(
            ActorSystemService actorService,
            String requestId) {
        
        try {
            // Obtener estadísticas del supervisor
            CompletionStage<com.serverless.actors.messages.SupervisorMessage.SupervisorStats> statsFuture = 
                actorService.getStatistics();
            
            var stats = statsFuture.toCompletableFuture().get(5, TimeUnit.SECONDS);
            
            Map<String, Object> responseBody = new HashMap<>();
            responseBody.put("success", true);
            responseBody.put("requestId", requestId);
            responseBody.put("stats", Map.of(
                "totalWorkers", stats.totalWorkers,
                "availableWorkers", stats.availableWorkers,
                "tasksProcessed", stats.tasksProcessed,
                "failedTasks", stats.failedTasks
            ));
            
            return createSuccessResponse(responseBody);
            
        } catch (Exception e) {
            logger.error("Error obteniendo estadísticas en request {}: {}", requestId, e.getMessage());
            return createErrorResponse(500, "Error obteniendo estadísticas: " + e.getMessage(), requestId);
        }
    }

    /**
     * Parsea el JSON del request en un objeto TaskRequest.
     */
    private TaskRequest parseTaskRequest(String body) throws Exception {
        JsonNode jsonNode = objectMapper.readTree(body);
        
        TaskRequest taskRequest = new TaskRequest();
        
        // Campos requeridos
        if (jsonNode.has("taskType")) {
            taskRequest.setTaskType(jsonNode.get("taskType").asText());
        } else {
            throw new IllegalArgumentException("Campo 'taskType' es requerido");
        }
        
        if (jsonNode.has("data")) {
            taskRequest.setData(jsonNode.get("data"));
        } else {
            throw new IllegalArgumentException("Campo 'data' es requerido");
        }
        
        // Campos opcionales
        if (jsonNode.has("taskId")) {
            taskRequest.setTaskId(jsonNode.get("taskId").asText());
        }
        
        if (jsonNode.has("shouldFail")) {
            taskRequest.setShouldFail(jsonNode.get("shouldFail").asBoolean());
        }
        
        return taskRequest;
    }

    /**
     * Crea una respuesta de éxito.
     */
    private APIGatewayProxyResponseEvent createSuccessResponse(Object body) {
        return createResponse(200, body);
    }

    /**
     * Crea una respuesta de error.
     */
    private APIGatewayProxyResponseEvent createErrorResponse(int statusCode, String message, String requestId) {
        Map<String, Object> errorBody = new HashMap<>();
        errorBody.put("success", false);
        errorBody.put("error", message);
        errorBody.put("requestId", requestId);
        errorBody.put("timestamp", System.currentTimeMillis());
        
        return createResponse(statusCode, errorBody);
    }

    /**
     * Crea una respuesta HTTP genérica.
     */
    private APIGatewayProxyResponseEvent createResponse(int statusCode, Object body) {
        APIGatewayProxyResponseEvent response = new APIGatewayProxyResponseEvent();
        response.setStatusCode(statusCode);
        
        // Headers CORS
        Map<String, String> headers = new HashMap<>();
        headers.put("Content-Type", "application/json");
        headers.put("Access-Control-Allow-Origin", "*");
        headers.put("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
        headers.put("Access-Control-Allow-Headers", "Content-Type, Authorization");
        response.setHeaders(headers);
        
        try {
            response.setBody(objectMapper.writeValueAsString(body));
        } catch (Exception e) {
            logger.error("Error serializando respuesta: {}", e.getMessage());
            response.setBody("{\"error\":\"Error interno serializando respuesta\"}");
            response.setStatusCode(500);
        }
        
        return response;
    }
} 