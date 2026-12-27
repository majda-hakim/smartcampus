variable "naming" {
  description = "Nom du projet"
  type        = string
  default     = "smartcampus"
}

variable "environment" {
  description = "Environnement de deploiement"
  type        = string
  default     = "dev"
}

variable "kubeconfig_path" {
  description = "Chemin local du kubeconfig"
  type        = string
  default     = "~/.kube/smartcampus-config"
}
