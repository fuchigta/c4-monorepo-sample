variable "region" {
  description = "OCI リージョン（例: ap-tokyo-1）"
  type        = string
  default     = "ap-tokyo-1"
}

variable "oci_config_profile" {
  description = "~/.oci/config のプロファイル名。API 鍵はリポジトリに置かない"
  type        = string
  default     = "DEFAULT"
}

variable "compartment_ocid" {
  description = "リソースを作るコンパートメントの OCID"
  type        = string
}

variable "ssh_public_key" {
  description = "VM に入れる SSH 公開鍵（公開鍵のみ。秘密鍵は渡さない）"
  type        = string
}

variable "admin_cidr" {
  description = "SSH（22）を許可する送信元 CIDR。0.0.0.0/0 は不可"
  type        = string
  validation {
    condition     = can(cidrhost(var.admin_cidr, 0)) && var.admin_cidr != "0.0.0.0/0"
    error_message = "admin_cidr は有効な CIDR で、0.0.0.0/0 以外にする。"
  }
}

variable "name_prefix" {
  description = "リソース名の接頭辞"
  type        = string
  default     = "travel"
}
