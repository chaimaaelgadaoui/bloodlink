# Stockage des sauvegardes chiffrees des bases de donnees [SCRUM-266]
# - acces prive : aucun acces anonyme, pare-feu du compte limite au sous-reseau de la VM (service endpoint) et a son IP publique ;
# - suppression automatique des copies de plus de 7 jours (variable retention_sauvegardes_jours) ;
# - suppression "douce" de 7 jours : un blob efface par erreur ou par un attaquant reste recuperable.
# Les sauvegardes sont chiffrees AVANT d'arriver ici (age) : Azure ne voit que des fichiers illisibles.
# Limite connue : ce compte est dans le groupe de ressources de l'environnement ; un "terraform destroy"
# supprime donc aussi les sauvegardes.

data "azurerm_client_config" "courant" {}

variable "retention_sauvegardes_jours" {
  description = "Nombre de jours de conservation des sauvegardes."
  type        = number
  default     = 7

  validation {
    condition     = var.retention_sauvegardes_jours >= 1 && var.retention_sauvegardes_jours <= 30
    error_message = "retention_sauvegardes_jours doit etre compris entre 1 et 30."
  }
}

locals {
  # Nom unique au monde (3 a 24 caracteres, minuscules et chiffres), stable pour un meme abonnement
  nom_stockage_sauvegardes = "stblsauv${substr(md5(data.azurerm_client_config.courant.subscription_id), 0, 12)}"
}

resource "azurerm_storage_account" "sauvegardes" {
  name                = local.nom_stockage_sauvegardes
  resource_group_name = azurerm_resource_group.principal.name
  location            = azurerm_resource_group.principal.location

  account_tier             = "Standard"
  account_replication_type = "LRS"
  account_kind             = "StorageV2"

  # Identite managee (sans aucun role : aucun droit tant qu'on n'en attribue pas)
  identity {
    type = "SystemAssigned"
  }

  min_tls_version                 = "TLS1_2"
  https_traffic_only_enabled      = true
  allow_nested_items_to_be_public = false

  blob_properties {
    delete_retention_policy {
      days = var.retention_sauvegardes_jours
    }
  }

  # Refus par defaut : seule la VM peut ecrire, reconnue par son sous-reseau (la VM et le stockage sont dans la meme
  # region, donc l'IP publique seule ne suffit pas). Les services Azure de confiance restent admis.
  network_rules {
    default_action             = "Deny"
    bypass                     = ["AzureServices"]
    ip_rules                   = [azurerm_public_ip.application.ip_address]
    virtual_network_subnet_ids = [azurerm_subnet.application.id]
  }

  tags = local.balises
}

resource "azurerm_storage_container" "sauvegardes" {
  name                  = "sauvegardes"
  storage_account_id    = azurerm_storage_account.sauvegardes.id
  container_access_type = "private"
}

# Rotation : les copies de plus de N jours sont supprimees par Azure
resource "azurerm_storage_management_policy" "rotation" {
  storage_account_id = azurerm_storage_account.sauvegardes.id

  rule {
    name    = "supprimer-anciennes-sauvegardes"
    enabled = true

    filters {
      blob_types   = ["blockBlob"]
      prefix_match = ["sauvegardes/"]
    }

    actions {
      base_blob {
        delete_after_days_since_modification_greater_than = var.retention_sauvegardes_jours
      }
    }
  }
}

output "stockage_sauvegardes" {
  description = "Compte de stockage des sauvegardes (nom public, aucun secret)."
  value       = azurerm_storage_account.sauvegardes.name
}
