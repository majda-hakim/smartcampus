locals {
  namespace_name = "${var.naming}-${var.environment}"
}

resource "kubernetes_namespace_v1" "smartcampus" {
  metadata {
    name = local.namespace_name

    labels = {
      app         = var.naming
      environment = var.environment
      managed-by  = "terraform"
    }
  }
}
