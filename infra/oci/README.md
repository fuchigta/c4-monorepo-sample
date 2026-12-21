# infra/oci — OpenTofu（OCI）

C4 デプロイメント図の「Oracle Cloud Infrastructure」ノードに対応する定義。対応表は [docs/wiki/deployment.md](../../docs/wiki/deployment.md)。

| モジュール | デプロイメント図のノード |
|---|---|
| `modules/network` | VCN（VCN・IGW・ルート表・セキュリティリスト・パブリックサブネット） |
| `modules/compute` | VM（api・notifier・PostgreSQL が同居） |

**apply しないこと**（サンプル）。Claude Code ではリポジトリの `.claude/settings.json` の deny が
`tofu apply`・`tofu destroy`（`-chdir` などを前に置く形を含む）を拒否する。検証は次の範囲まで:

```sh
export TF_PLUGIN_CACHE_DIR=~/workspace/work/.tofu-plugin-cache   # /tmp は小さいので使わない
tofu init -backend=false
tofu fmt -recursive -check
tofu validate
```

認証情報はコードにも `terraform.tfvars` にも書かない。OCI の API 鍵は `~/.oci/config`（`oci_config_profile`）で渡す。
`terraform.tfvars.example` をコピーして、コンパートメント OCID・SSH 公開鍵・管理用 CIDR だけを入れる。
