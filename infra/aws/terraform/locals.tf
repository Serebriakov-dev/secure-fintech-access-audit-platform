locals {
  name = "${var.project_name}-${var.environment}"

  availability_zones = slice(
    data.aws_availability_zones.available.names,
    0,
    var.availability_zone_count
  )

  public_subnets = [
    for index, _ in local.availability_zones : cidrsubnet(var.vpc_cidr, 4, index)
  ]

  private_subnets = [
    for index, _ in local.availability_zones : cidrsubnet(var.vpc_cidr, 4, index + 4)
  ]

  control_plane_subnets = [
    for index, _ in local.availability_zones : cidrsubnet(var.vpc_cidr, 4, index + 8)
  ]

  tags = merge(
    {
      Project     = var.project_name
      Environment = var.environment
      ManagedBy   = "Terraform"
      Repository  = "secure-fintech-access-audit-platform"
    },
    var.additional_tags
  )

  cluster_access_entries = {
    for role_arn in var.cluster_admin_role_arns :
    "administrator-${substr(sha1(role_arn), 0, 12)}" => {
      principal_arn = role_arn

      policy_associations = {
        cluster_administrator = {
          policy_arn = "arn:aws:eks::aws:cluster-access-policy/AmazonEKSClusterAdminPolicy"
          access_scope = {
            type = "cluster"
          }
        }
      }
    }
  }
}
