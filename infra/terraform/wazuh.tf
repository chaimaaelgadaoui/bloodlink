# VM Wazuh (mini-SOC) : creee seulement si activer_wazuh = true [SCRUM-258]
# Sous-reseau et pare-feu separes : aucune entree depuis Internet. L'IP publique sert uniquement
# a la sortie (mises a jour, paquets). Administration par rebond SSH via la VM applicative.

resource "azurerm_subnet" "wazuh" {
  count = var.activer_wazuh ? 1 : 0

  name                 = "snet-wazuh"
  resource_group_name  = azurerm_resource_group.principal.name
  virtual_network_name = azurerm_virtual_network.principal.name
  address_prefixes     = ["10.10.2.0/24"]
}

# Aucune regle ajoutee : les regles par defaut d'Azure refusent Internet et autorisent le reseau virtuel.
resource "azurerm_network_security_group" "wazuh" {
  count = var.activer_wazuh ? 1 : 0

  name                = "nsg-wazuh-${var.env}"
  resource_group_name = azurerm_resource_group.principal.name
  location            = azurerm_resource_group.principal.location
  tags                = local.balises
}

resource "azurerm_subnet_network_security_group_association" "wazuh" {
  count = var.activer_wazuh ? 1 : 0

  subnet_id                 = azurerm_subnet.wazuh[0].id
  network_security_group_id = azurerm_network_security_group.wazuh[0].id
}

resource "azurerm_public_ip" "wazuh" {
  count = var.activer_wazuh ? 1 : 0

  name                = "pip-wazuh-${var.env}"
  resource_group_name = azurerm_resource_group.principal.name
  location            = azurerm_resource_group.principal.location
  allocation_method   = "Static"
  sku                 = "Standard"
  tags                = local.balises
}

resource "azurerm_network_interface" "wazuh" {
  count = var.activer_wazuh ? 1 : 0

  name                = "nic-wazuh-${var.env}"
  resource_group_name = azurerm_resource_group.principal.name
  location            = azurerm_resource_group.principal.location
  tags                = local.balises

  ip_configuration {
    name                          = "principale"
    subnet_id                     = azurerm_subnet.wazuh[0].id
    private_ip_address_allocation = "Dynamic"
    public_ip_address_id          = azurerm_public_ip.wazuh[0].id
  }
}

resource "azurerm_linux_virtual_machine" "wazuh" {
  count = var.activer_wazuh ? 1 : 0

  name                  = "vm-wazuh-${var.env}"
  resource_group_name   = azurerm_resource_group.principal.name
  location              = azurerm_resource_group.principal.location
  size                  = var.taille_vm_wazuh
  admin_username        = var.utilisateur_admin
  network_interface_ids = [azurerm_network_interface.wazuh[0].id]
  tags                  = local.balises

  # Identite managee sans aucun role : aucun droit sur Azure tant qu'on n'en attribue pas.
  identity {
    type = "SystemAssigned"
  }

  disable_password_authentication = true
  admin_ssh_key {
    username   = var.utilisateur_admin
    public_key = var.cle_ssh_publique
  }

  # Durcissement seulement : l'installation de Wazuh se fait apres la creation de la VM.
  custom_data = base64encode(file("${path.module}/cloud-init-wazuh.yaml"))

  os_disk {
    name                 = "osdisk-wazuh-${var.env}"
    caching              = "ReadWrite"
    storage_account_type = "StandardSSD_LRS"
    disk_size_gb         = 64
  }

  source_image_reference {
    publisher = "Canonical"
    offer     = "ubuntu-24_04-lts"
    sku       = "server"
    version   = "latest"
  }

  depends_on = [azurerm_subnet_network_security_group_association.wazuh]
}

output "ip_privee_wazuh" {
  description = "Adresse privee de la VM Wazuh (rebond SSH depuis la VM applicative)."
  value       = var.activer_wazuh ? azurerm_network_interface.wazuh[0].private_ip_address : null
}
