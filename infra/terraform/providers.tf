# Infrastructure Azure de BloodLink [SCRUM-258]

terraform {
  required_version = ">= 1.14.0, < 2.0.0"

  required_providers {
    azurerm = {
      source  = "hashicorp/azurerm"
      version = "~> 4.0"
    }
  }

  # Etat distant avec verrouillage. Les valeurs (compte de stockage, conteneur, cle) seront
  # passees a "terraform init -backend-config=..." quand le compte Azure existera.
  # Validation sans Azure : terraform init -backend=false
  backend "azurerm" {}
}

provider "azurerm" {
  features {}
}
