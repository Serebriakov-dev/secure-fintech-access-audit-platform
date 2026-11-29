{{- define "secure-fintech-platform.name" -}}
{{- default .Chart.Name .Values.nameOverride | trunc 63 | trimSuffix "-" -}}
{{- end -}}

{{- define "secure-fintech-platform.fullname" -}}
{{- if .Values.fullnameOverride -}}
{{- .Values.fullnameOverride | trunc 63 | trimSuffix "-" -}}
{{- else -}}
{{- printf "%s-%s" .Release.Name (include "secure-fintech-platform.name" .) | trunc 63 | trimSuffix "-" -}}
{{- end -}}
{{- end -}}

{{- define "secure-fintech-platform.chart" -}}
{{- printf "%s-%s" .Chart.Name .Chart.Version | replace "+" "_" | trunc 63 | trimSuffix "-" -}}
{{- end -}}

{{- define "secure-fintech-platform.labels" -}}
helm.sh/chart: {{ include "secure-fintech-platform.chart" . }}
app.kubernetes.io/name: {{ include "secure-fintech-platform.name" . }}
app.kubernetes.io/instance: {{ .Release.Name }}
app.kubernetes.io/version: {{ .Chart.AppVersion | quote }}
app.kubernetes.io/managed-by: {{ .Release.Service }}
app.kubernetes.io/part-of: secure-fintech-platform
{{- end -}}

{{- define "secure-fintech-platform.selectorLabels" -}}
app.kubernetes.io/name: {{ include "secure-fintech-platform.name" .root }}
app.kubernetes.io/instance: {{ .root.Release.Name }}
app.kubernetes.io/component: {{ .component }}
{{- end -}}

{{- define "secure-fintech-platform.serviceName" -}}
{{- printf "%s-%s" (include "secure-fintech-platform.fullname" .root) .component | trunc 63 | trimSuffix "-" -}}
{{- end -}}

{{- define "secure-fintech-platform.configMapName" -}}
{{- printf "%s-runtime" (include "secure-fintech-platform.fullname" .) | trunc 63 | trimSuffix "-" -}}
{{- end -}}

{{- define "secure-fintech-platform.serviceAccountName" -}}
{{- if .Values.serviceAccount.create -}}
{{- default (include "secure-fintech-platform.fullname" .) .Values.serviceAccount.name -}}
{{- else -}}
{{- required "serviceAccount.name is required when serviceAccount.create is false" .Values.serviceAccount.name -}}
{{- end -}}
{{- end -}}

{{- define "secure-fintech-platform.image" -}}
{{- printf "%s/%s/%s:%s" .root.Values.global.imageRegistry .root.Values.global.imageRepository .service.imageName .root.Values.global.imageTag -}}
{{- end -}}
