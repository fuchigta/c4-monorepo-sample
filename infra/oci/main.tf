# 出張申請システムの本番配置（C4 デプロイメント図の「Oracle Cloud Infrastructure」ノード）。
# モジュール境界はデプロイメント図のノードに対応させる（docs/wiki/deployment.md）。
#   modules/network  … VCN ノード（VCN・IGW・ルート表・セキュリティリスト・パブリックサブネット）
#   modules/compute  … VM ノード（api・notifier・PostgreSQL が同居する 1 台）
# Cloudflare Pages（Web フロントエンドの配信）はこの定義の対象外。
#
# このサンプルでは apply しない。検証は `tofu init -backend=false && tofu validate` まで。

module "network" {
  source           = "./modules/network"
  compartment_ocid = var.compartment_ocid
  name_prefix      = var.name_prefix
  admin_cidr       = var.admin_cidr
}

module "compute" {
  source           = "./modules/compute"
  compartment_ocid = var.compartment_ocid
  name_prefix      = var.name_prefix
  subnet_id        = module.network.public_subnet_id
  ssh_public_key   = var.ssh_public_key
}
