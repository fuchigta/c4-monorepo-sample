output "vm_public_ip" {
  description = "VM のパブリック IP（Web フロントエンドの VITE_API_BASE_URL の向き先を決めるのに使う）"
  value       = module.compute.public_ip
}

output "vcn_id" {
  value = module.network.vcn_id
}
