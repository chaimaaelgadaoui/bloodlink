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

variable "utilisateur_admin" {
  description = "Compte administrateur de la VM (connexion par cle SSH uniquement)."
  type        = string
  default     = "bloodlink"
}

variable "cle_ssh_publique" {
  description = "Cle SSH PUBLIQUE (contenu du fichier .pub) autorisee sur la VM. Jamais la cle privee."
  type        = string

  validation {
    condition     = can(regex("^(ssh-ed25519|ssh-rsa|ecdsa-sha2-nistp256) ", var.cle_ssh_publique))
    error_message = "cle_ssh_publique doit etre une cle publique OpenSSH (ssh-ed25519 conseillee)."
  }
}

variable "version_k3s" {
  description = "Version de K3s installee par cloud-init (canal stable, epinglee pour une VM reproductible)."
  type        = string
  default     = "v1.37.3+k3s1"
}

locals {
  balises = {
    owner  = var.owner
    env    = var.env
    sprint = var.sprint
  }
}

variable "activer_wazuh" {
  description = "Creer la VM Wazuh (mini-SOC). Desactivee par defaut pour economiser le credit."
  type        = bool
  default     = false
}

variable "taille_vm_wazuh" {
  description = "Taille de la VM Wazuh."
  type        = string
  default     = "Standard_B2ms"
}

variable "heure_arret" {
  description = "Heure d'arret automatique des VM (HHMM, heure du Maroc)."
  type        = string
  default     = "2000"

  validation {
    condition     = can(regex("^([01][0-9]|2[0-3])[0-5][0-9]$", var.heure_arret))
    error_message = "heure_arret doit etre au format HHMM, par exemple 2000."
  }
}

variable "budget_montant" {
  description = "Budget mensuel surveille, dans la devise de l'abonnement."
  type        = number
  default     = 200
}
