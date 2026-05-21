pipeline {
    agent any

    environment {
        COMPOSE_PROJECT_NAME = 'minio-file-storage'
        APP_URL              = 'http://localhost:8080'
    }

    options {
        timestamps()
        buildDiscarder(logRotator(numToKeepStr: '10'))
    }

    stages {
        stage('Checkout') {
            steps { checkout scm }
        }

        stage('Test') {
            steps {
                sh 'mvn -B -ntp test'
            }
            post {
                always { junit 'target/surefire-reports/*.xml' }
            }
        }

        stage('Package') {
            steps {
                sh 'mvn -B -ntp clean package -DskipTests'
            }
            post {
                success { archiveArtifacts artifacts: 'target/*.jar', fingerprint: true }
            }
        }

        stage('Build & Deploy (docker-compose)') {
            steps {
                sh '''
                    docker compose -p ${COMPOSE_PROJECT_NAME} build app
                    docker compose -p ${COMPOSE_PROJECT_NAME} up -d
                '''
            }
        }

        stage('Smoke Test') {
            steps {
                sh '''
                    for i in $(seq 1 30); do
                        if curl -sf ${APP_URL}/v3/api-docs >/dev/null; then
                            echo "App is up"
                            exit 0
                        fi
                        sleep 2
                    done
                    echo "App failed smoke test"
                    docker compose -p ${COMPOSE_PROJECT_NAME} logs --tail 200 app || true
                    exit 1
                '''
            }
        }
    }

    post {
        failure {
            sh 'docker compose -p ${COMPOSE_PROJECT_NAME} logs --tail 200 || true'
        }
        cleanup {
            sh 'docker image prune -f --filter "until=24h" || true'
        }
    }
}
