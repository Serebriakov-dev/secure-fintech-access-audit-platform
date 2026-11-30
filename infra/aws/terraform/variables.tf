variable "project_name" {
  description = "Short project name used in AWS resource names and tags."
  type        = string
  default     = "secure-fintech"

  validation {
    condition     = can(regex("^[a-z][a-z0-9-]{2,20}$", var.project_name))
    error_message = "project_name must be 3-21 lowercase letters, numbers, or hyphens."
  }
}

variable "environment" {
  description = "Deployment environment name."
  type        = string
  default     = "development"

  validation {
    condition     = contains(["development", "staging", "production"], var.environment)
    error_message = "environment must be development, staging, or production."
  }
}

variable "aws_region" {
  description = "AWS region for the platform."
  type        = string
  default     = "eu-central-1"
}

variable "vpc_cidr" {
  description = "CIDR block assigned to the platform VPC."
  type        = string
  default     = "10.42.0.0/16"

  validation {
    condition     = can(cidrnetmask(var.vpc_cidr))
    error_message = "vpc_cidr must be a valid IPv4 CIDR block."
  }
}

variable "availability_zone_count" {
  description = "Number of availability zones used by the VPC and EKS cluster."
  type        = number
  default     = 3

  validation {
    condition     = var.availability_zone_count >= 2 && var.availability_zone_count <= 3
    error_message = "availability_zone_count must be 2 or 3."
  }
}

variable "single_nat_gateway" {
  description = "Use one NAT gateway to reduce development cost. Set false for production availability."
  type        = bool
  default     = true
}

variable "kubernetes_version" {
  description = "Amazon EKS Kubernetes minor version."
  type        = string
  default     = "1.36"
}

variable "cluster_endpoint_public_access" {
  description = "Expose the EKS API endpoint publicly. Private access is always enabled."
  type        = bool
  default     = false
}

variable "cluster_endpoint_public_access_cidrs" {
  description = "Trusted CIDRs for the public EKS API endpoint when it is enabled."
  type        = list(string)
  default     = []

  validation {
    condition = alltrue([
      for cidr in var.cluster_endpoint_public_access_cidrs : can(cidrnetmask(cidr))
    ])
    error_message = "Every cluster endpoint allow-list entry must be a valid IPv4 CIDR."
  }
}

variable "cluster_admin_role_arns" {
  description = "IAM role ARNs granted EKS cluster-administrator access through access entries."
  type        = set(string)
  default     = []

  validation {
    condition = alltrue([
      for arn in var.cluster_admin_role_arns : can(regex("^arn:aws:iam::[0-9]{12}:role/.+$", arn))
    ])
    error_message = "Every cluster administrator must be an IAM role ARN."
  }
}

variable "node_instance_types" {
  description = "EC2 instance types for the managed worker node group."
  type        = list(string)
  default     = ["m7i.large"]

  validation {
    condition     = length(var.node_instance_types) > 0
    error_message = "At least one worker instance type is required."
  }
}

variable "node_min_size" {
  description = "Minimum managed worker node count."
  type        = number
  default     = 2
}

variable "node_desired_size" {
  description = "Desired managed worker node count."
  type        = number
  default     = 2
}

variable "node_max_size" {
  description = "Maximum managed worker node count."
  type        = number
  default     = 6
}

variable "node_volume_size_gib" {
  description = "Encrypted gp3 root-volume size for each worker node."
  type        = number
  default     = 50

  validation {
    condition     = var.node_volume_size_gib >= 20 && var.node_volume_size_gib <= 500
    error_message = "node_volume_size_gib must be between 20 and 500."
  }
}

variable "deletion_protection" {
  description = "Protect the EKS cluster from accidental deletion."
  type        = bool
  default     = true
}

variable "additional_tags" {
  description = "Additional AWS tags merged with the mandatory project tags."
  type        = map(string)
  default     = {}
}
