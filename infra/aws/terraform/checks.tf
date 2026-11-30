check "node_group_capacity" {
  assert {
    condition = (
      var.node_min_size <= var.node_desired_size &&
      var.node_desired_size <= var.node_max_size
    )
    error_message = "Worker capacity must satisfy min_size <= desired_size <= max_size."
  }
}

check "restricted_public_endpoint" {
  assert {
    condition = (
      !var.cluster_endpoint_public_access ||
      (
        length(var.cluster_endpoint_public_access_cidrs) > 0 &&
        !contains(var.cluster_endpoint_public_access_cidrs, "0.0.0.0/0")
      )
    )
    error_message = "A public EKS endpoint requires a non-empty restricted CIDR allow-list."
  }
}

check "production_nat_availability" {
  assert {
    condition     = var.environment != "production" || !var.single_nat_gateway
    error_message = "Production must use one NAT gateway per availability zone."
  }
}
