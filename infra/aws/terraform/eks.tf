# EKS worker nodes currently need outbound access through the NAT gateway
# until private AWS service endpoints and explicit egress rules are provisioned.
#trivy:ignore:AVD-AWS-0104:exp:2027-03-31
module "eks" {
  source  = "terraform-aws-modules/eks/aws"
  version = "21.30.2"

  name               = local.name
  kubernetes_version = var.kubernetes_version

  authentication_mode                      = "API"
  enable_cluster_creator_admin_permissions = false
  access_entries                           = local.cluster_access_entries
  endpoint_private_access                  = true
  endpoint_public_access                   = var.cluster_endpoint_public_access
  endpoint_public_access_cidrs             = var.cluster_endpoint_public_access_cidrs
  deletion_protection                      = var.deletion_protection
  enabled_log_types                        = ["api", "audit", "authenticator", "controllerManager", "scheduler"]
  cloudwatch_log_group_retention_in_days   = 90
  cloudwatch_log_group_class               = "STANDARD"
  create_cloudwatch_log_group              = true
  create_kms_key                           = true
  kms_key_enable_default_policy            = true
  kms_key_deletion_window_in_days          = 30
  encryption_config                        = { resources = ["secrets"] }
  enable_irsa                              = true
  compute_config                           = { enabled = false }
  upgrade_policy                           = { support_type = "STANDARD" }

  vpc_id                   = module.vpc.vpc_id
  subnet_ids               = module.vpc.private_subnets
  control_plane_subnet_ids = module.vpc.intra_subnets

  addons = {
    coredns = {
      most_recent = true
    }
    eks-pod-identity-agent = {
      before_compute = true
      most_recent    = true
    }
    kube-proxy = {
      most_recent = true
    }
    vpc-cni = {
      before_compute = true
      most_recent    = true
    }
  }

  eks_managed_node_groups = {
    platform = {
      name = "${local.name}-platform"

      ami_type       = "AL2023_x86_64_STANDARD"
      instance_types = var.node_instance_types
      capacity_type  = "ON_DEMAND"

      min_size     = var.node_min_size
      desired_size = var.node_desired_size
      max_size     = var.node_max_size

      update_config = {
        max_unavailable_percentage = 33
      }

      metadata_options = {
        http_endpoint               = "enabled"
        http_protocol_ipv6          = "disabled"
        http_put_response_hop_limit = 1
        http_tokens                 = "required"
      }

      block_device_mappings = {
        xvda = {
          device_name = "/dev/xvda"
          ebs = {
            encrypted             = true
            volume_size           = var.node_volume_size_gib
            volume_type           = "gp3"
            delete_on_termination = true
          }
        }
      }

      labels = {
        workload = "platform"
      }

      tags = local.tags
    }
  }

  tags = local.tags
}
