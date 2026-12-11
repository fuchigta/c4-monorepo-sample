variable "compartment_ocid" {
  type = string
}

variable "name_prefix" {
  type = string
}

variable "admin_cidr" {
  description = "SSH を許可する送信元 CIDR"
  type        = string
}

variable "vcn_cidr" {
  type    = string
  default = "10.0.0.0/16"
}

variable "public_subnet_cidr" {
  type    = string
  default = "10.0.1.0/24"
}
