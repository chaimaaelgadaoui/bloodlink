variable "region" {
  description = "Region Azure (a choisir parmi les regions autorisees de l'abonnement)."
  type        = string
}

variable "taille_vm" {
  description = "Taille de la VM applicative (choisie dans N-21)."
  type        = string
}

variable "etiquette_dns" {
  description = "Etiquette DNS de l'IP publique : <etiquette>.<region>.cloudapp.azure.com (unique dans la region)."
  type        = string
}

variable "owner" {
  description = "Balise owner : responsable des ressources."
  type        = string
}

variable "env" {
  description = "Balise env : environnement (par exemple staging)."
  type        = string
}

variable "sprint" {
  description = "Balise sprint."
  type        = string
}

variable "ip_ssh" {
  description = "Adresse IPv4 autorisee temporairement en SSH. null (defaut) : aucun port SSH ouvert."
  type        = string
  default     = null

  validation {
    condition     = var.ip_ssh == null || can(cidrnetmask("${var.ip_ssh}/32"))
    error_message = "ip_ssh doit etre une seule adresse IPv4, sans masque."
  }
}

locals {
  balises = {
    owner  = var.owner
    env    = var.env
    sprint = var.sprint
  }
}
