package com.serverless.actors.model;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Modelo de datos para las respuestas de tareas procesadas por los actores worker.
 * Incluye el resultado de la operación y metadatos sobre el procesamiento.
 */
public class TaskResponse {
    @JsonProperty("taskId")
    private String taskId;
    
    @JsonProperty("success")
    private boolean success;
    
    @JsonProperty("result")
    private Object result;
    
    @JsonProperty("error")
    private String error;
    
    @JsonProperty("processingTimeMs")
    private long processingTimeMs;
    
    @JsonProperty("workerActorPath")
    private String workerActorPath;
    
    @JsonProperty("timestamp")
    private long timestamp;

    public TaskResponse() {
        this.timestamp = System.currentTimeMillis();
    }

    public TaskResponse(String taskId, boolean success, Object result, String error, 
                       long processingTimeMs, String workerActorPath) {
        this.taskId = taskId;
        this.success = success;
        this.result = result;
        this.error = error;
        this.processingTimeMs = processingTimeMs;
        this.workerActorPath = workerActorPath;
        this.timestamp = System.currentTimeMillis();
    }

    // Métodos estáticos para crear respuestas
    public static TaskResponse success(String taskId, Object result, long processingTimeMs, String workerPath) {
        return new TaskResponse(taskId, true, result, null, processingTimeMs, workerPath);
    }

    public static TaskResponse failure(String taskId, String error, long processingTimeMs, String workerPath) {
        return new TaskResponse(taskId, false, null, error, processingTimeMs, workerPath);
    }

    // Getters y Setters
    public String getTaskId() {
        return taskId;
    }

    public void setTaskId(String taskId) {
        this.taskId = taskId;
    }

    public boolean isSuccess() {
        return success;
    }

    public void setSuccess(boolean success) {
        this.success = success;
    }

    public Object getResult() {
        return result;
    }

    public void setResult(Object result) {
        this.result = result;
    }

    public String getError() {
        return error;
    }

    public void setError(String error) {
        this.error = error;
    }

    public long getProcessingTimeMs() {
        return processingTimeMs;
    }

    public void setProcessingTimeMs(long processingTimeMs) {
        this.processingTimeMs = processingTimeMs;
    }

    public String getWorkerActorPath() {
        return workerActorPath;
    }

    public void setWorkerActorPath(String workerActorPath) {
        this.workerActorPath = workerActorPath;
    }

    public long getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(long timestamp) {
        this.timestamp = timestamp;
    }

    @Override
    public String toString() {
        return "TaskResponse{" +
                "taskId='" + taskId + '\'' +
                ", success=" + success +
                ", result=" + result +
                ", error='" + error + '\'' +
                ", processingTimeMs=" + processingTimeMs +
                ", workerActorPath='" + workerActorPath + '\'' +
                ", timestamp=" + timestamp +
                '}';
    }
} 