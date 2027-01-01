# Reseau de BloodLink : groupe de ressources, reseau virtuel, pare-feu et IP publique [SCRUM-258]

resource "azurerm_resource_group" "principal" {
  name     = "rg-bloodlink-${var.env}"
  location = var.region
  tags     = local.balises
}

resource "azurerm_virtual_network" "principal" {
  name                = "vnet-bloodlink-${var.env}"
  resource_group_name = azurerm_resource_group.principal.name
  location            = azurerm_resource_group.principal.location
  address_space       = ["10.10.0.0/16"]
  tags                = local.balises
}

resource "azurerm_subnet" "application" {
  name                 = "snet-application"
  resource_group_name  = azurerm_resource_group.principal.name
  virtual_network_name = azurerm_virtual_network.principal.name
  address_prefixes     = ["10.10.1.0/24"]
  # Le stockage des sauvegardes est dans la meme region : Azure ignore alors la regle "IP publique" et ne reconnait
  # la VM que par son sous-reseau (service endpoint + regle de reseau virtuel dans sauvegarde.tf) [SCRUM-266].
  service_endpoints = ["Microsoft.Storage"]
}

# Les regles sont des ressources separees : la regle SSH temporaire s'ajoute et se retire seule.
resource "azurerm_network_security_group" "application" {
  name                = "nsg-bloodlink-${var.env}"
  resource_group_name = azurerm_resource_group.principal.name
  location            = azurerm_resource_group.principal.location
  tags                = local.balises
}

# Risque accepte : application web publique, seuls 80 et 443 ouverts a Internet. Revision : 2027-01-15.
#trivy:ignore:AZU-0047
resource "azurerm_network_security_rule" "web" {
  name                        = "autoriser-http-https"
  priority                    = 100
  direction                   = "Inbound"
  access                      = "Allow"
  protocol                    = "Tcp"
  source_address_prefix       = "Internet"
  source_port_range           = "*"
  destination_address_prefix  = "*"
  destination_port_ranges     = ["80", "443"]
  resource_group_name         = azurerm_resource_group.principal.name
  network_security_group_name = azurerm_network_security_group.application.name
}

# Creee seulement si ip_ssh est renseignee : par defaut, aucun port SSH ouvert.
resource "azurerm_network_security_rule" "ssh_temporaire" {
  count = var.ip_ssh == null ? 0 : 1

  name                        = "autoriser-ssh-temporaire"
  priority                    = 110
  direction                   = "Inbound"
  access                      = "Allow"
  protocol                    = "Tcp"
  source_address_prefix       = "${var.ip_ssh}/32"
  source_port_range           = "*"
  destination_address_prefix  = "*"
  destination_port_range      = "22"
  resource_group_name         = azurerm_resource_group.principal.name
  network_security_group_name = azurerm_network_security_group.application.name
}

resource "azurerm_subnet_network_security_group_association" "application" {
  subnet_id                 = azurerm_subnet.application.id
  network_security_group_id = azurerm_network_security_group.application.id
}

resource "azurerm_public_ip" "application" {
  name                = "pip-bloodlink-${var.env}"
  resource_group_name = azurerm_resource_group.principal.name
  location            = azurerm_resource_group.principal.location
  allocation_method   = "Static"
  sku                 = "Standard"
  domain_name_label   = var.etiquette_dns
  tags                = local.balises
}

output "url_publique" {
  description = "Adresse gratuite *.cloudapp.azure.com de l'application."
  value       = azurerm_public_ip.application.fqdn
}
