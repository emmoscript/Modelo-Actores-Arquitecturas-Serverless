# Actor Model Serverless - Semana 14

![Java](https://img.shields.io/badge/Java-11-orange)
![Akka](https://img.shields.io/badge/Akka-2.6.21-blue)
![AWS Lambda](https://img.shields.io/badge/AWS-Lambda-orange)
![Maven](https://img.shields.io/badge/Maven-3.6+-green)

Implementación de un sistema de **Modelo de Actores** con **Akka** desplegado en **AWS Lambda**, demostrando patrones de supervisión, tolerancia a fallos y arquitectura serverless.

## 📋 Tabla de Contenidos

- [Descripción del Proyecto](#descripción-del-proyecto)
- [Arquitectura](#arquitectura)
- [Modelo de Actores Implementado](#modelo-de-actores-implementado)
- [Patrones de Supervisión](#patrones-de-supervisión)
- [Configuración del Entorno](#configuración-del-entorno)
- [Instalación y Compilación](#instalación-y-compilación)
- [Despliegue en AWS](#despliegue-en-aws)
- [Uso de la API](#uso-de-la-api)
- [Ejemplos de Pruebas](#ejemplos-de-pruebas)
- [Tolerancia a Fallos](#tolerancia-a-fallos)
- [Análisis: Actores vs Serverless Puro](#análisis-actores-vs-serverless-puro)
- [Estructura del Código](#estructura-del-código)
- [Troubleshooting](#troubleshooting)

## 🎯 Descripción del Proyecto

Este proyecto implementa un **microservicio basado en el Modelo de Actores** usando **Akka** (Java) que se despliega como una **función serverless** en **AWS Lambda**. El sistema demuestra:

- **Patrones de Supervisión**: Actores supervisor que gestionan workers con reinicio automático
- **Tolerancia a Fallos**: Manejo de errores con reinicio de actores sin perder el estado del sistema
- **Concurrencia Sin Locks**: Uso del modelo de actores para evitar problemas de concurrencia
- **Arquitectura Serverless**: Escalabilidad automática y modelo pay-per-use

### Tipos de Tareas Soportadas

1. **Suma de Números** (`sum`): Suma elementos de un array numérico
2. **Procesamiento de Strings** (`stringProcess`): Transformación y limpieza de texto

## 🏗️ Arquitectura

```mermaid
graph TB
    A[API Gateway] --> B[Lambda Function]
    B --> C[ActorSystemService]
    C --> D[TaskSupervisorActor]
    D --> E[TaskWorkerActor 1]
    D --> F[TaskWorkerActor 2] 
    D --> G[TaskWorkerActor 3]
    
    subgraph "Supervision Strategy"
        D -.->|supervises| E
        D -.->|supervises| F
        D -.->|supervises| G
        D -.->|restart on failure| E
    end
    
    subgraph "Message Flow"
        H[HTTP Request] --> A
        A --> B
        B --> C
        C -->|AssignTask| D
        D -->|ProcessTask| E
        E -->|TaskResponse| D
        D -->|TaskCompleted| C
        C --> B
        B --> A
        A --> I[HTTP Response]
    end
```

## 🎭 Modelo de Actores Implementado

### Jerarquía de Actores

```
ActorSystem (ServerlessActorSystem)
└── TaskSupervisorActor (supervisor principal)
    ├── TaskWorkerActor-0 (worker 1)
    ├── TaskWorkerActor-1 (worker 2)
    └── TaskWorkerActor-2 (worker 3)
```

### Tipos de Mensajes

#### SupervisorMessage
- `AssignTask`: Asigna una nueva tarea a un worker disponible
- `TaskCompleted`: Notifica que un worker completó una tarea
- `RegisterWorker`: Registra un nuevo worker en el pool
- `GetStats`: Obtiene estadísticas del supervisor

#### WorkerMessage
- `ProcessTask`: Procesa una tarea específica
- `WorkerReady`: Indica que el worker está listo
- `SimulateFailure`: Simula un fallo para testing

## 🛡️ Patrones de Supervisión

### Estrategia de Supervisión Implementada

```java
Behavior<WorkerMessage> workerBehavior = Behaviors.supervise(TaskWorkerActor.create(workerName))
    .onFailure(Exception.class, SupervisorStrategy.restart()
        .withLimit(3, Duration.ofMinutes(1)) // Máximo 3 reinicios por minuto
        .withLoggingEnabled(true));
```

### Características de Tolerancia a Fallos

- **Reinicio Automático**: Los workers se reinician automáticamente si fallan
- **Límite de Reinicios**: Máximo 3 reinicios por minuto para evitar loops infinitos
- **Aislamiento**: El fallo de un worker no afecta a otros workers
- **Estado del Supervisor**: El supervisor mantiene su estado durante reinicios de workers

## ⚙️ Configuración del Entorno

### Prerequisitos

1. **Java 11+**
   ```bash
   java -version
   ```

2. **Maven 3.6+**
   ```bash
   mvn -version
   ```

3. **AWS CLI**
   ```bash
   aws --version
   aws configure  # Configurar credenciales
   ```

4. **SAM CLI**
   ```bash
   pip install aws-sam-cli
   sam --version
   ```

### Variables de Entorno

```bash
export AWS_DEFAULT_REGION=us-east-1
export AWS_PROFILE=default  # o tu perfil AWS
```

## 🔨 Instalación y Compilación

### 1. Clonar y Navegar al Proyecto

```bash
cd serverless14
```

### 2. Compilar el Proyecto

```bash
# Limpiar builds anteriores
mvn clean

# Compilar y ejecutar tests
mvn test

# Crear JAR con dependencias
mvn package
```

El JAR resultante estará en: `target/actor-model-serverless-1.0.0.jar`

### 3. Verificar Compilación

```bash
# Verificar que el JAR se creó correctamente
ls -la target/actor-model-serverless-1.0.0.jar

# Verificar contenido del JAR
jar tf target/actor-model-serverless-1.0.0.jar | grep -E "(Actor|Lambda)"
```

## 🚀 Despliegue en AWS

### Opción 1: Script Automatizado (Recomendado)

```bash
# Hacer el script ejecutable
chmod +x scripts/deploy.sh

# Desplegar en dev (por defecto)
./scripts/deploy.sh

# Desplegar en staging
./scripts/deploy.sh staging

# Desplegar en prod
./scripts/deploy.sh prod
```

### Opción 2: Comandos Manuales

```bash
# 1. Build SAM
sam build --use-container

# 2. Deploy SAM
sam deploy \
  --template-file .aws-sam/build/template.yaml \
  --stack-name actor-model-serverless-dev \
  --s3-bucket YOUR_DEPLOYMENT_BUCKET \
  --capabilities CAPABILITY_IAM \
  --region us-east-1 \
  --parameter-overrides Environment=dev \
  --no-confirm-changeset
```

### 3. Obtener URL del API

```bash
# Obtener endpoints del stack
aws cloudformation describe-stacks \
  --stack-name actor-model-serverless-dev \
  --query 'Stacks[0].Outputs' \
  --output table
```

## 📡 Uso de la API

### Endpoints Disponibles

| Método | Endpoint | Descripción |
|--------|----------|-------------|
| GET | `/health` | Estado del sistema |
| GET | `/stats` | Estadísticas del supervisor |
| POST | `/process` | Procesar tarea |

### Formato de Request

```json
{
  "taskType": "sum|stringProcess",
  "data": "datos_para_procesar",
  "taskId": "id_unico_opcional",
  "shouldFail": false
}
```

### Ejemplos de Uso

#### 1. Health Check

```bash
curl -X GET "https://YOUR_API_URL/health"
```

**Respuesta:**
```json
{
  "healthy": true,
  "systemInfo": "ActorSystem[name=ServerlessActorSystem, workers=3]",
  "requestId": "12345-67890",
  "timestamp": 1691234567890
}
```

#### 2. Estadísticas del Sistema

```bash
curl -X GET "https://YOUR_API_URL/stats"
```

**Respuesta:**
```json
{
  "success": true,
  "requestId": "12345-67890",
  "stats": {
    "totalWorkers": 3,
    "availableWorkers": 3,
    "tasksProcessed": 42,
    "failedTasks": 2
  }
}
```

#### 3. Suma de Números

```bash
curl -X POST "https://YOUR_API_URL/process" \
  -H "Content-Type: application/json" \
  -d '{
    "taskType": "sum",
    "data": [1, 2, 3, 4, 5],
    "taskId": "test-sum-001"
  }'
```

**Respuesta:**
```json
{
  "success": true,
  "requestId": "abc123",
  "task": {
    "taskId": "test-sum-001",
    "success": true,
    "result": 15,
    "processingTimeMs": 234,
    "workerActorPath": "akka://ServerlessActorSystem/user/worker-1",
    "timestamp": 1691234567890
  }
}
```

#### 4. Procesamiento de String

```bash
curl -X POST "https://YOUR_API_URL/process" \
  -H "Content-Type: application/json" \
  -d '{
    "taskType": "stringProcess",
    "data": "Hello World, Test!",
    "taskId": "test-string-001"
  }'
```

**Respuesta:**
```json
{
  "success": true,
  "requestId": "def456",
  "task": {
    "taskId": "test-string-001",
    "success": true,
    "result": "PROCESSED[HELLO_WORLD_TEST]_LENGTH[16]_WORKER[worker-2]_TASKS[1]",
    "processingTimeMs": 187,
    "workerActorPath": "akka://ServerlessActorSystem/user/worker-2",
    "timestamp": 1691234567890
  }
}
```

## 🧪 Ejemplos de Pruebas

### Tests de Tolerancia a Fallos

#### 1. Simular Fallo en Worker

```bash
curl -X POST "https://YOUR_API_URL/process" \
  -H "Content-Type: application/json" \
  -d '{
    "taskType": "sum",
    "data": [1, 2, 3],
    "shouldFail": true,
    "taskId": "failure-test-001"
  }'
```

**Comportamiento Esperado:**
- El worker fallará intencionalmente
- El supervisor detectará el fallo
- El worker será reiniciado automáticamente
- Se retornará una respuesta de error
- Los logs mostrarán el proceso de supervisión

#### 2. Test de Carga Concurrente

```bash
# Script para enviar múltiples requests simultáneos
for i in {1..10}; do
  curl -X POST "https://YOUR_API_URL/process" \
    -H "Content-Type: application/json" \
    -d "{\"taskType\":\"sum\",\"data\":[1,2,3,4,5],\"taskId\":\"load-test-$i\"}" &
done
wait
```

### Tests de Validación

Usar los ejemplos en `examples/test-requests.json` para validar diferentes escenarios.

## 🛡️ Tolerancia a Fallos

### Demostraciones de Fallo y Recuperación

#### 1. Fallo de Worker Individual

```java
// En TaskWorkerActor.java - línea ~60
if (message.task.isShouldFail()) {
    throw new RuntimeException("Fallo simulado para testing");
}
```

**Proceso de Recuperación:**
1. Worker recibe tarea con `shouldFail: true`
2. Worker lanza RuntimeException
3. Supervisor detecta el fallo
4. Supervisor reinicia el worker
5. Worker reiniciado queda disponible para nuevas tareas

#### 2. Logs de Supervisión

```
[INFO] TaskWorker worker-1 iniciado en ruta: akka://ServerlessActorSystem/user/worker-1
[ERROR] Worker worker-1 falló procesando tarea failure-test-001: Fallo simulado
[WARN] Worker worker-1 simulando fallo: Fallo simulado para testing
[INFO] TaskWorker worker-1 iniciado en ruta: akka://ServerlessActorSystem/user/worker-1  # Reinicio
```

### Estrategias de Recuperación

1. **Restart Strategy**: Reinicio inmediato del actor que falló
2. **Circuit Breaker**: Límite de 3 reinicios por minuto
3. **Escalation**: Si los reinicios se agotan, el supervisor puede escalate
4. **Isolation**: Otros workers continúan funcionando normalmente

## 📊 Análisis: Actores vs Serverless Puro

### Modelo de Actores

#### Ventajas ✅
- **Concurrencia sin locks**: Cada actor procesa mensajes secuencialmente
- **Tolerancia a fallos integrada**: Patrones de supervisión automáticos
- **Estado encapsulado**: Cada actor mantiene su propio estado
- **Escalabilidad horizontal**: Fácil agregar más workers
- **Modelo de mensajes**: Comunicación asíncrona tipo-segura

#### Desventajas ❌
- **Overhead de memoria**: ActorSystem requiere más memoria
- **Complejidad**: Curva de aprendizaje más alta
- **Cold start**: Inicialización del ActorSystem toma tiempo

### Serverless Puro (Funciones sin estado)

#### Ventajas ✅
- **Simplicidad**: Funciones stateless más fáciles de entender
- **Cold start rápido**: Menos tiempo de inicialización
- **Escalabilidad automática**: AWS maneja la concurrencia
- **Menor overhead**: Menos memoria por invocación

#### Desventajas ❌
- **No hay estado persistente**: Cada invocación es independiente
- **Tolerancia a fallos manual**: Hay que implementar reintentos manualmente
- **Concurrencia compleja**: Manejo de locks si se requiere estado compartido
- **Menos control**: Dependes de la plataforma para manejo de errores

### Comparación de Rendimiento

| Aspecto | Actores | Serverless Puro |
|---------|---------|------------------|
| **Cold Start** | ~2-3 segundos | ~500ms |
| **Warm Execution** | ~100-300ms | ~50-150ms |
| **Memoria** | ~300-500MB | ~128-256MB |
| **Concurrencia** | Excelente | Buena |
| **Tolerancia a Fallos** | Excelente | Manual |
| **Complejidad** | Alta | Baja |

### Recomendaciones de Uso

**Usar Actores cuando:**
- Necesitas concurrencia compleja
- Requieres tolerancia a fallos sofisticada
- El estado debe persistir entre operaciones
- Tienes workflows de larga duración

**Usar Serverless Puro cuando:**
- Funciones simples y stateless
- Cold start es crítico
- Operaciones rápidas e independientes
- Presupuesto de memoria limitado

## 📁 Estructura del Código

```
src/main/java/com/serverless/actors/
├── lambda/
│   └── ActorModelLambdaHandler.java      # Handler principal de Lambda
├── messages/
│   ├── SupervisorMessage.java            # Mensajes del supervisor
│   └── WorkerMessage.java                # Mensajes de workers
├── model/
│   ├── TaskRequest.java                  # Modelo de request
│   └── TaskResponse.java                 # Modelo de response
├── service/
│   └── ActorSystemService.java           # Servicio singleton del ActorSystem
├── supervisor/
│   └── TaskSupervisorActor.java          # Actor supervisor principal
└── workers/
    └── TaskWorkerActor.java              # Actor worker para procesamiento

scripts/
└── deploy.sh                            # Script automatizado de despliegue

examples/
└── test-requests.json                   # Ejemplos de requests y collection Postman

template.yaml                            # Template SAM para AWS
pom.xml                                  # Configuración Maven
```

### Componentes Clave

#### 1. ActorModelLambdaHandler
- **Propósito**: Handler principal de AWS Lambda
- **Responsabilidades**: 
  - Routing de HTTP requests
  - Inicialización del ActorSystem
  - Manejo de errores y timeouts
  - Serialización JSON

#### 2. TaskSupervisorActor
- **Propósito**: Actor supervisor que gestiona el pool de workers
- **Responsabilidades**:
  - Crear y supervisar workers
  - Distribuir tareas (round-robin)
  - Manejar fallos con reinicio automático
  - Mantener estadísticas

#### 3. TaskWorkerActor
- **Propósito**: Actor worker que procesa tareas específicas
- **Responsabilidades**:
  - Procesar tareas de suma y strings
  - Simular fallos para testing
  - Reportar resultados al supervisor

#### 4. ActorSystemService
- **Propósito**: Servicio singleton para gestionar el ActorSystem
- **Responsabilidades**:
  - Inicialización lazy del ActorSystem
  - Interfaz simplificada para Lambda
  - Manejo de timeouts y errores

## 🔧 Troubleshooting

### Problemas Comunes

#### 1. Error de Cold Start Timeout

**Síntoma**: Lambda timeout durante inicialización
```
Task timed out after 30.00 seconds
```

**Solución**:
- Aumentar timeout en `template.yaml`
- Optimizar inicialización del ActorSystem
- Usar provisioned concurrency

#### 2. Out of Memory Error

**Síntoma**: 
```
java.lang.OutOfMemoryError: Java heap space
```

**Solución**:
- Aumentar memoria en `template.yaml` (mínimo 1024MB)
- Ajustar `JAVA_TOOL_OPTIONS`
- Revisar pool de workers

#### 3. Actor System No Responde

**Síntoma**: Requests cuelgan o timeout
```
java.util.concurrent.TimeoutException
```

**Solución**:
- Verificar logs de actores
- Aumentar timeout en requests
- Revisar estado del supervisor

### Comandos de Debugging

```bash
# Ver logs de Lambda
aws logs tail /aws/lambda/actor-model-serverless-dev --follow

# Describir stack
aws cloudformation describe-stacks --stack-name actor-model-serverless-dev

# Test local con SAM
sam local start-api

# Invocar función directamente
aws lambda invoke \
  --function-name actor-model-serverless-dev \
  --payload '{"httpMethod":"GET","path":"/health"}' \
  response.json
```

### Performance Tuning

#### JVM Options Recomendadas
```yaml
Environment:
  Variables:
    JAVA_TOOL_OPTIONS: >
      -XX:+UseG1GC 
      -XX:MaxRAMPercentage=75 
      -XX:+UnlockExperimentalVMOptions 
      -XX:+UseJVMCICompiler
```

#### Configuración de Memoria
- **Mínimo**: 1024MB para ActorSystem
- **Recomendado**: 1536MB para mejor performance
- **Máximo**: 3008MB si el presupuesto lo permite

## 📚 Referencias y Recursos

### Documentación Oficial
- [Akka Actors Documentation](https://doc.akka.io/docs/akka/current/typed/actors.html)
- [AWS Lambda Java Runtime](https://docs.aws.amazon.com/lambda/latest/dg/java-handler.html)
- [AWS SAM Documentation](https://docs.aws.amazon.com/serverless-application-model/)

### Tutoriales y Artículos
- [Introduction to the Actor Model](https://www.brianstorti.com/the-actor-model/)
- [Akka Supervision and Monitoring](https://doc.akka.io/docs/akka/current/typed/fault-tolerance.html)
- [Serverless Java Best Practices](https://aws.amazon.com/blogs/compute/best-practices-for-java-apps-on-aws-lambda/)

### Herramientas de Desarrollo
- [IntelliJ IDEA Plugin for Akka](https://plugins.jetbrains.com/plugin/12345-akka-toolkit)
- [AWS Toolkit for IntelliJ](https://plugins.jetbrains.com/plugin/11349-aws-toolkit)
- [Postman Collection](examples/test-requests.json)

---

## 🎥 Video de Demostración

El video de demostración incluye:

1. **Explicación de la Arquitectura** (3 min)
   - Diagrama del sistema de actores
   - Patrones de supervisión implementados
   - Flujo de mensajes

2. **Demo del Código** (5 min)
   - Walkthrough del código fuente
   - Explicación de componentes clave
   - Patrones de diseño utilizados

3. **Despliegue en AWS** (3 min)
   - Proceso de build y deploy
   - Configuración de infraestructura
   - Verificación del despliegue

4. **Pruebas de Funcionamiento** (4 min)
   - Tests de suma y string processing
   - Demostración de tolerancia a fallos
   - Verificación de reinicio de actores

5. **Análisis y Conclusiones** (3 min)
   - Comparación actores vs serverless puro
   - Ventajas y limitaciones
   - Casos de uso recomendados

**Link del Video**: [Añadir link del video aquí]

---

**Desarrollado por**: [Tu Nombre]  
**Curso**: Arquitecturas de Software Avanzadas  
**Universidad**: [Tu Universidad]  
**Fecha**: Agosto 2024 #   M o d e l o - A c t o r e s - A r q u i t e c t u r a s - S e r v e r l e s s  
 