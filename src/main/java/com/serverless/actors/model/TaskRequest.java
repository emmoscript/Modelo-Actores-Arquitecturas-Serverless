package com.serverless.actors.model;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Modelo de datos para las solicitudes de tareas que serán procesadas por los actores worker.
 * Soporta diferentes tipos de operaciones: suma de números y procesamiento de strings.
 */
public class TaskRequest {
    @JsonProperty("taskType")
    private String taskType; // "sum" o "stringProcess"
    
    @JsonProperty("data")
    private Object data; // Array de números para suma, string para procesamiento
    
    @JsonProperty("taskId")
    private String taskId; // ID único de la tarea
    
    @JsonProperty("shouldFail")
    private boolean shouldFail = false; // Para simular fallos intencionalmente

    public TaskRequest() {
        // Constructor por defecto para Jackson
    }

    public TaskRequest(String taskType, Object data, String taskId) {
        this.taskType = taskType;
        this.data = data;
        this.taskId = taskId;
    }

    public TaskRequest(String taskType, Object data, String taskId, boolean shouldFail) {
        this.taskType = taskType;
        this.data = data;
        this.taskId = taskId;
        this.shouldFail = shouldFail;
    }

    // Getters y Setters
    public String getTaskType() {
        return taskType;
    }

    public void setTaskType(String taskType) {
        this.taskType = taskType;
    }

    public Object getData() {
        return data;
    }

    public void setData(Object data) {
        this.data = data;
    }

    public String getTaskId() {
        return taskId;
    }

    public void setTaskId(String taskId) {
        this.taskId = taskId;
    }

    public boolean isShouldFail() {
        return shouldFail;
    }

    public void setShouldFail(boolean shouldFail) {
        this.shouldFail = shouldFail;
    }

    @Override
    public String toString() {
        return "TaskRequest{" +
                "taskType='" + taskType + '\'' +
                ", data=" + data +
                ", taskId='" + taskId + '\'' +
                ", shouldFail=" + shouldFail +
                '}';
    }
} 