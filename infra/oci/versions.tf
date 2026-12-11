terraform {
  required_version = ">= 1.8"
  required_providers {
    oci = {
      source  = "oracle/oci"
      version = "~> 9.16"
    }
  }
}

# 認証情報はここに書かない。~/.oci/config（既定プロファイル）か TF_VAR_* / OCI_* 環境変数で渡す。
provider "oci" {
  region              = var.region
  config_file_profile = var.oci_config_profile
}
