# VM applicative : Ubuntu LTS + K3s, configuree par cloud-init [SCRUM-258]

resource "azurerm_network_interface" "application" {
  name                = "nic-bloodlink-${var.env}"
  resource_group_name = azurerm_resource_group.principal.name
  location            = azurerm_resource_group.principal.location
  tags                = local.balises

  ip_configuration {
    name                          = "principale"
    subnet_id                     = azurerm_subnet.application.id
    private_ip_address_allocation = "Dynamic"
    public_ip_address_id          = azurerm_public_ip.application.id
  }
}

resource "azurerm_linux_virtual_machine" "application" {
  name                  = "vm-bloodlink-${var.env}"
  resource_group_name   = azurerm_resource_group.principal.name
  location              = azurerm_resource_group.principal.location
  size                  = var.taille_vm
  admin_username        = var.utilisateur_admin
  network_interface_ids = [azurerm_network_interface.application.id]
  tags                  = local.balises

  # Identite managee sans aucun role : aucun droit sur Azure tant qu'on n'en attribue pas.
  identity {
    type = "SystemAssigned"
  }

  # Connexion par cle SSH uniquement : aucun mot de passe.
  disable_password_authentication = true
  admin_ssh_key {
    username   = var.utilisateur_admin
    public_key = var.cle_ssh_publique
  }

  custom_data = base64encode(templatefile("${path.module}/cloud-init.yaml.tftpl", {
    version_k3s = var.version_k3s
  }))

  os_disk {
    name                 = "osdisk-bloodlink-${var.env}"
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
}
