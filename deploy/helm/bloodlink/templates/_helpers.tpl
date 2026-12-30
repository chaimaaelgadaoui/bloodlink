{{/* Etiquettes communes a tous les objets */}}
{{- define "bloodlink.labels" -}}
app.kubernetes.io/part-of: bloodlink
app.kubernetes.io/managed-by: {{ .Release.Service }}
app.kubernetes.io/instance: {{ .Release.Name }}
{{- /* "+" interdit dans une etiquette : Flux construit le chart depuis Git en version 0.1.0+<commit> [SCRUM-262] */}}
helm.sh/chart: {{ printf "%s-%s" .Chart.Name .Chart.Version | replace "+" "_" | trunc 63 | trimSuffix "-" }}
{{- end -}}

{{/* Image d'un service : <prefix><nom>:<tag> (tag propre au service possible) */}}
{{- define "bloodlink.image" -}}
{{- $root := index . 0 -}}{{- $nom := index . 1 -}}{{- $svc := index . 2 -}}
{{- printf "%s%s:%s" $root.Values.image.prefix $nom (default $root.Values.image.tag $svc.tag) -}}
{{- end -}}

{{/* securityContext de pod pour un composant d'infrastructure (UID de l'image officielle) */}}
{{- define "bloodlink.podSecurityInfra" -}}
runAsNonRoot: true
runAsUser: {{ .uid }}
runAsGroup: {{ .gid }}
fsGroup: {{ .gid }}
seccompProfile:
  type: RuntimeDefault
{{- end -}}

{{/* ServiceAccount sans aucun droit ni jeton */}}
{{- define "bloodlink.serviceAccount" -}}
{{- $root := index . 0 -}}{{- $nom := index . 1 -}}
apiVersion: v1
kind: ServiceAccount
metadata:
  name: {{ $nom }}
  labels:
    {{- include "bloodlink.labels" $root | nindent 4 }}
    app.kubernetes.io/name: {{ $nom }}
automountServiceAccountToken: false
{{- end -}}
