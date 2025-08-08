package com.serverless.actors;

import com.serverless.actors.model.TaskRequest;
import com.serverless.actors.model.TaskResponse;
import com.serverless.actors.service.ActorSystemService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests básicos para el ActorSystemService.
 * Verifica funcionalidad core del sistema de actores.
 */
public class ActorSystemServiceTest {

    private ActorSystemService actorService;

    @BeforeEach
    void setUp() {
        // Usar un pool pequeño para tests
        actorService = ActorSystemService.getInstance(2);
    }

    @AfterEach
    void tearDown() {
        if (actorService != null) {
            actorService.shutdown();
        }
    }

    @Test
    void testSystemHealthy() {
        assertTrue(actorService.isHealthy(), "Actor system should be healthy");
    }

    @Test
    void testSumTaskProcessing() throws Exception {
        // Arrange
        TaskRequest sumTask = new TaskRequest("sum", Arrays.asList(1, 2, 3, 4, 5), "test-sum");

        // Act
        CompletionStage<TaskResponse> future = actorService.processTask(sumTask);
        TaskResponse response = future.toCompletableFuture().get(10, TimeUnit.SECONDS);

        // Assert
        assertNotNull(response);
        assertTrue(response.isSuccess());
        assertEquals("test-sum", response.getTaskId());
        assertEquals(15.0, response.getResult());
        assertTrue(response.getProcessingTimeMs() > 0);
        assertNotNull(response.getWorkerActorPath());
    }

    @Test
    void testStringProcessingTask() throws Exception {
        // Arrange
        TaskRequest stringTask = new TaskRequest("stringProcess", "Hello World!", "test-string");

        // Act
        CompletionStage<TaskResponse> future = actorService.processTask(stringTask);
        TaskResponse response = future.toCompletableFuture().get(10, TimeUnit.SECONDS);

        // Assert
        assertNotNull(response);
        assertTrue(response.isSuccess());
        assertEquals("test-string", response.getTaskId());
        assertNotNull(response.getResult());
        assertTrue(response.getResult().toString().contains("PROCESSED"));
        assertTrue(response.getResult().toString().contains("HELLO_WORLD"));
    }

    @Test
    void testFailureHandling() throws Exception {
        // Arrange
        TaskRequest failTask = new TaskRequest("sum", Arrays.asList(1, 2, 3), "test-fail", true);

        // Act
        CompletionStage<TaskResponse> future = actorService.processTask(failTask);
        TaskResponse response = future.toCompletableFuture().get(10, TimeUnit.SECONDS);

        // Assert
        assertNotNull(response);
        assertFalse(response.isSuccess());
        assertEquals("test-fail", response.getTaskId());
        assertNotNull(response.getError());
        assertTrue(response.getError().contains("Fallo simulado"));
    }

    @Test
    void testConcurrentTasks() throws Exception {
        // Arrange
        TaskRequest task1 = new TaskRequest("sum", Arrays.asList(1, 2), "concurrent-1");
        TaskRequest task2 = new TaskRequest("sum", Arrays.asList(3, 4), "concurrent-2");
        TaskRequest task3 = new TaskRequest("stringProcess", "test", "concurrent-3");

        // Act - Ejecutar tareas concurrentemente
        CompletionStage<TaskResponse> future1 = actorService.processTask(task1);
        CompletionStage<TaskResponse> future2 = actorService.processTask(task2);
        CompletionStage<TaskResponse> future3 = actorService.processTask(task3);

        // Wait for all
        TaskResponse response1 = future1.toCompletableFuture().get(10, TimeUnit.SECONDS);
        TaskResponse response2 = future2.toCompletableFuture().get(10, TimeUnit.SECONDS);
        TaskResponse response3 = future3.toCompletableFuture().get(10, TimeUnit.SECONDS);

        // Assert
        assertTrue(response1.isSuccess());
        assertTrue(response2.isSuccess());
        assertTrue(response3.isSuccess());
        assertEquals(3.0, response1.getResult());
        assertEquals(7.0, response2.getResult());
        assertTrue(response3.getResult().toString().contains("TEST"));
    }

    @Test
    void testInvalidTaskType() throws Exception {
        // Arrange
        TaskRequest invalidTask = new TaskRequest("invalid", "data", "test-invalid");

        // Act
        CompletionStage<TaskResponse> future = actorService.processTask(invalidTask);
        TaskResponse response = future.toCompletableFuture().get(10, TimeUnit.SECONDS);

        // Assert
        assertNotNull(response);
        assertFalse(response.isSuccess());
        assertNotNull(response.getError());
        assertTrue(response.getError().contains("no soportado"));
    }

    @Test
    void testSystemInfo() {
        // Act
        String systemInfo = actorService.getSystemInfo();

        // Assert
        assertNotNull(systemInfo);
        assertTrue(systemInfo.contains("ActorSystem"));
        assertTrue(systemInfo.contains("workers=2"));
    }
} 