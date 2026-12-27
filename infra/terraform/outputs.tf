output "namespace_name" {
  description = "Nom du namespace SmartCampus"
  value       = kubernetes_namespace_v1.smartcampus.metadata[0].name
}

output "namespace_id" {
  description = "ID du namespace Kubernetes"
  value       = kubernetes_namespace_v1.smartcampus.id
}
