#!/bin/bash

# Script de despliegue para Actor Model Serverless
# Automatiza el proceso de build, test y deploy en AWS

set -e  # Salir en caso de error

# Variables de configuración
ENVIRONMENT=${1:-dev}
STACK_NAME="actor-model-serverless-$ENVIRONMENT"
REGION=${AWS_DEFAULT_REGION:-us-east-1}
BUCKET_PREFIX="actor-model-deploy"

# Colores para output
RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
BLUE='\033[0;34m'
NC='\033[0m' # No Color

# Funciones de utilidad
log_info() {
    echo -e "${BLUE}[INFO]${NC} $1"
}

log_success() {
    echo -e "${GREEN}[SUCCESS]${NC} $1"
}

log_warning() {
    echo -e "${YELLOW}[WARNING]${NC} $1"
}

log_error() {
    echo -e "${RED}[ERROR]${NC} $1"
}

# Verificar prerequisitos
check_prerequisites() {
    log_info "Verificando prerequisitos..."
    
    # Verificar Java
    if ! command -v java &> /dev/null; then
        log_error "Java no está instalado"
        exit 1
    fi
    
    # Verificar Maven
    if ! command -v mvn &> /dev/null; then
        log_error "Maven no está instalado"
        exit 1
    fi
    
    # Verificar AWS CLI
    if ! command -v aws &> /dev/null; then
        log_error "AWS CLI no está instalado"
        exit 1
    fi
    
    # Verificar SAM CLI
    if ! command -v sam &> /dev/null; then
        log_error "SAM CLI no está instalado"
        log_info "Instalar con: pip install aws-sam-cli"
        exit 1
    fi
    
    # Verificar credenciales AWS
    if ! aws sts get-caller-identity &> /dev/null; then
        log_error "Credenciales AWS no configuradas"
        log_info "Configurar con: aws configure"
        exit 1
    fi
    
    log_success "Todos los prerequisitos están satisfechos"
}

# Compilar y empaquetar el proyecto
build_project() {
    log_info "Compilando proyecto Maven..."
    
    # Limpiar builds anteriores
    mvn clean
    
    # Compilar y ejecutar tests
    log_info "Ejecutando tests..."
    mvn test
    
    # Crear JAR con dependencias
    log_info "Creando JAR con dependencias..."
    mvn package
    
    # Verificar que el JAR se creó correctamente
    if [ ! -f "target/actor-model-serverless-1.0.0.jar" ]; then
        log_error "JAR no se generó correctamente"
        exit 1
    fi
    
    log_success "Proyecto compilado exitosamente"
}

# Crear bucket S3 para despliegue si no existe
create_deployment_bucket() {
    BUCKET_NAME="$BUCKET_PREFIX-$ENVIRONMENT-$(date +%s)"
    
    log_info "Creando bucket de despliegue: $BUCKET_NAME"
    
    if aws s3 mb s3://$BUCKET_NAME --region $REGION; then
        log_success "Bucket $BUCKET_NAME creado"
        echo $BUCKET_NAME > .deployment-bucket
    else
        log_error "Error creando bucket de despliegue"
        exit 1
    fi
}

# Obtener o crear bucket de despliegue
get_deployment_bucket() {
    if [ -f ".deployment-bucket" ]; then
        BUCKET_NAME=$(cat .deployment-bucket)
        if aws s3 ls s3://$BUCKET_NAME &> /dev/null; then
            log_info "Usando bucket existente: $BUCKET_NAME"
        else
            log_warning "Bucket listado no existe, creando nuevo..."
            create_deployment_bucket
        fi
    else
        create_deployment_bucket
    fi
}

# Desplegar usando SAM
deploy_sam() {
    log_info "Iniciando despliegue SAM..."
    
    get_deployment_bucket
    
    # Build SAM
    log_info "Ejecutando SAM build..."
    sam build --use-container
    
    # Deploy SAM
    log_info "Ejecutando SAM deploy..."
    sam deploy \
        --template-file .aws-sam/build/template.yaml \
        --stack-name $STACK_NAME \
        --s3-bucket $BUCKET_NAME \
        --capabilities CAPABILITY_IAM \
        --region $REGION \
        --parameter-overrides Environment=$ENVIRONMENT \
        --no-confirm-changeset
    
    log_success "Despliegue completado"
}

# Obtener información del stack desplegado
get_stack_info() {
    log_info "Obteniendo información del stack..."
    
    # Obtener outputs del stack
    OUTPUTS=$(aws cloudformation describe-stacks \
        --stack-name $STACK_NAME \
        --region $REGION \
        --query 'Stacks[0].Outputs' \
        --output table)
    
    echo "$OUTPUTS"
    
    # Obtener URL del API Gateway
    API_URL=$(aws cloudformation describe-stacks \
        --stack-name $STACK_NAME \
        --region $REGION \
        --query 'Stacks[0].Outputs[?OutputKey==`ActorModelApi`].OutputValue' \
        --output text)
    
    log_success "API desplegado en: $API_URL"
    echo "$API_URL" > .api-url
}

# Ejecutar tests básicos contra la API desplegada
test_deployment() {
    if [ ! -f ".api-url" ]; then
        log_error "URL de API no encontrada"
        return 1
    fi
    
    API_URL=$(cat .api-url)
    log_info "Ejecutando tests básicos contra: $API_URL"
    
    # Test health check
    log_info "Probando health check..."
    if curl -s -f "${API_URL}health" > /dev/null; then
        log_success "Health check OK"
    else
        log_error "Health check falló"
        return 1
    fi
    
    # Test suma básica
    log_info "Probando suma básica..."
    RESPONSE=$(curl -s -X POST "${API_URL}process" \
        -H "Content-Type: application/json" \
        -d '{"taskType":"sum","data":[1,2,3,4,5]}')
    
    if echo "$RESPONSE" | grep -q '"success":true'; then
        log_success "Test de suma OK"
    else
        log_error "Test de suma falló"
        echo "Respuesta: $RESPONSE"
        return 1
    fi
    
    log_success "Todos los tests básicos pasaron"
}

# Limpiar recursos temporales
cleanup() {
    log_info "Limpiando recursos temporales..."
    
    # Limpiar archivos temporales
    rm -f .deployment-bucket .api-url
    
    log_success "Limpieza completada"
}

# Función de ayuda
show_usage() {
    echo "Uso: $0 [ENVIRONMENT]"
    echo ""
    echo "ENVIRONMENT: dev (default), staging, prod"
    echo ""
    echo "Ejemplos:"
    echo "  $0          # Despliega en dev"
    echo "  $0 staging  # Despliega en staging"
    echo "  $0 prod     # Despliega en prod"
    echo ""
    echo "El script realiza:"
    echo "1. Verificación de prerequisitos"
    echo "2. Compilación y empaquetado"
    echo "3. Despliegue en AWS"
    echo "4. Tests básicos"
}

# Función principal
main() {
    if [[ "$1" == "-h" || "$1" == "--help" ]]; then
        show_usage
        exit 0
    fi
    
    log_info "=== Iniciando despliegue de Actor Model Serverless ==="
    log_info "Environment: $ENVIRONMENT"
    log_info "Region: $REGION"
    log_info "Stack: $STACK_NAME"
    echo ""
    
    check_prerequisites
    build_project
    deploy_sam
    get_stack_info
    test_deployment
    
    log_success "=== Despliegue completado exitosamente ==="
    log_info "Para eliminar el stack: aws cloudformation delete-stack --stack-name $STACK_NAME --region $REGION"
}

# Trap para cleanup en caso de error
trap cleanup EXIT

# Ejecutar función principal
main "$@" 