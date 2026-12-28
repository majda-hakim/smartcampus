pipeline {
    agent any

    options {
        disableConcurrentBuilds()
        timestamps()
    }

    environment {
        KUBECONFIG = '/var/lib/jenkins/.kube/smartcampus-config'
        NAMESPACE = 'smartcampus-dev'
        PATH = "/mnt/c/Program Files/Kubernetes/Minikube:${env.PATH}"
    }

    triggers {
        pollSCM('H/5 * * * *')
    }

    stages {
        stage('Maven - Tests') {
            steps {
                sh 'mvn clean test'
            }
        }

        stage('Frontend - Validation') {
            steps {
                dir('frontend') {
                    sh 'npm ci'
                    sh 'npm test'
                    sh 'npm run lint'
                    sh 'npm run build'
                }
            }
        }

        stage('Ansible - Preparation') {
            steps {
                dir('infra/ansible') {
                    sh 'ansible-playbook -i inventory.ini playbook.yml'
                }
            }
        }

        stage('Terraform - Infrastructure') {
            steps {
                dir('infra/terraform') {
                    sh '''
                        terraform init -input=false
                        terraform validate

                        if ! terraform state list | grep -Fxq kubernetes_namespace_v1.smartcampus; then
                            if kubectl get namespace "$NAMESPACE" >/dev/null 2>&1; then
                                terraform import kubernetes_namespace_v1.smartcampus "$NAMESPACE"
                            fi
                        fi

                        terraform apply -auto-approve -input=false
                    '''
                }
            }
        }

        stage('Docker - Build') {
            steps {
                sh 'docker build -t smartcampus:${BUILD_NUMBER}-ci .'
                sh 'docker build -t smartcampus-frontend:${BUILD_NUMBER}-ci ./frontend'
            }
        }

        stage('Minikube - Load Image') {
            steps {
                sh 'minikube.exe image load smartcampus:${BUILD_NUMBER}-ci'
                sh 'minikube.exe image load smartcampus-frontend:${BUILD_NUMBER}-ci'
            }
        }

        stage('Kubernetes - Deployment') {
            steps {
                sh '''
                    bash scripts/create-secret.sh

                    kubectl apply -n "$NAMESPACE" -f k8s/configmap.yaml
                    kubectl apply -n "$NAMESPACE" -f k8s/postgres.yaml
                    kubectl apply -n "$NAMESPACE" -f k8s/service.yaml
                    kubectl apply -n "$NAMESPACE" -f k8s/frontend.yaml

                    kubectl set image --local -f k8s/deployment.yaml \
                        smartcampus=smartcampus:${BUILD_NUMBER}-ci -o yaml |
                        kubectl apply -n "$NAMESPACE" -f -

                    kubectl set image deployment/smartcampus-frontend \
                        frontend=smartcampus-frontend:${BUILD_NUMBER}-ci -n "$NAMESPACE"

                    kubectl rollout status deployment/smartcampus \
                        -n "$NAMESPACE" --timeout=1800s
                    kubectl rollout status deployment/smartcampus-frontend \
                        -n "$NAMESPACE" --timeout=600s
                '''
            }
        }

        stage('Verification') {
            steps {
                sh 'kubectl get deployments,pods,services,pvc -n "$NAMESPACE"'
            }
        }
    }

    post {
        success {
            echo 'CI/CD SmartCampus SUCCESS'
        }
        failure {
            echo 'CI/CD SmartCampus FAILED'
        }
    }
}