# Maitrise des couts de l'essai gratuit : arret automatique le soir et alerte de budget [SCRUM-258]

# Arret avec liberation des VM chaque soir. Le redemarrage est manuel.
resource "azurerm_dev_test_global_vm_shutdown_schedule" "vm" {
  for_each = merge(
    { application = azurerm_linux_virtual_machine.application.id },
    var.activer_wazuh ? { wazuh = azurerm_linux_virtual_machine.wazuh[0].id } : {}
  )

  virtual_machine_id    = each.value
  location              = azurerm_resource_group.principal.location
  daily_recurrence_time = var.heure_arret
  timezone              = "Morocco Standard Time"
  tags                  = local.balises

  notification_settings {
    enabled = false
  }
}

# Alerte par e-mail (roles Owner de l'abonnement) a 30 %, 60 % et 90 % du budget depense.
# Une alerte previent seulement : elle n'arrete aucune ressource.
resource "azurerm_consumption_budget_resource_group" "principal" {
  name              = "budget-bloodlink-${var.env}"
  resource_group_id = azurerm_resource_group.principal.id
  amount            = var.budget_montant
  time_grain        = "Monthly"

  time_period {
    start_date = formatdate("YYYY-MM-01'T'00:00:00Z", plantimestamp())
  }

  dynamic "notification" {
    for_each = toset(["30", "60", "90"])

    content {
      threshold      = tonumber(notification.value)
      threshold_type = "Actual"
      operator       = "GreaterThanOrEqualTo"
      contact_roles  = ["Owner"]
    }
  }

  # La date de debut est fixee a la creation : elle ne doit pas changer les mois suivants.
  lifecycle {
    ignore_changes = [time_period]
  }
}
