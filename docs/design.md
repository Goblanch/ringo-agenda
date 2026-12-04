# Ringo Agenda - Documentación de diseño

> Versión 0.1 · 2026-12-04

## Índice

---

## 1. Introducción

### 1.1 Propósito

Este documento fija qué debe hacer la versión 1 de Ringo Agenda, qué queda fuera y qué tecnologías se usarán. Es la referencia para diseñoar, implementar y validar el sistema.

### 1.2 Alcance

Ringo Agenda es un asistente personal de agenda al que se habla por Telegram, en texto o con notas de voz. Apunta eventos, envía recordatorios y resúmenes, y responde en el mismo formato en el que se le habla. Se ejecuta en un mini PC en casa del usuario.

La v1 cubre un único usuario, idoma español y solo funciones de agenda. El asistente se llama Ringo y tiene personalidad de colega cercano.

### 1.3 Glosario

| Término | Significado |
| --- | --- |
| Evento | Algo con fecha que el usuario quiere apuntar: examen, cita, clase o tarea con fecha |
| Evento de todo el día | Evento con fecha pero sin hora de inicio ni de fin |
| Evento recurrente | Evento que se repite según una regla (por ejemplo, todos los martes a las 10:00) |
| Ocurrencia | Cada repetición concreta de un evento recurrente |
| Recordatorio | Aviso programado ligado a un evento o a una ocurrencia |
| Resumen | Mensaje periódico (diario, semanal o mensual) con los eventos de un periodo, comentado por la IA |
| Cerebro | Servicio en Python que gestiona Telegram, la voz y el LLM |
| Core | Servicio en Java/Spring Boot que gestiona eventos, recordatorios, el scheduler y la base de datos |
| LLM | Modelo de lenguaje que interpreta los mensajes y redacta las respuestas |
| STT / TTS | Voz a texto / texto a voz |

---

## 2. Descripción general

### 2.1 Arquitectura

El sistema son dos servicios y una base de datos en el mini PC, cada uno en su conmtenedor Docker. Se comunican por HTTP/REST en los dos sentidos.

```mermaid
flowchart LR
    U["Tu móvil<br/>App de Telegram"] <--> T["Servidores de Telegram"]
    T <-->|long polling| B
    B <-->|LLM, STT, TTS| AI["APIs de IA"]
    subgraph PC["Mini PC · Docker Compose"]
        B["Cerebro<br/>Python"] <-->|REST| C["Core<br/>Java / Spring Boot"]
        C <--> DB[("Base de datos")]
    end
```

- **Cerebro (Python)**: recoge los mensajes de Telegram por long polling, transcribe los audios, llama al LLM con herramientas, genera la voz y responde. Guarda el historial reciente de la conversación, pero nunca datos de la agenda.
- **Core (Java/Spring Boot)**: única fuente de verdad. Expone la API REST de eventos, recordatorios y resúmenes, valida, guarda en la base de datos y ejecuta el scheduler.
- **Flujo de entrada**: usuario → Telegram → cerebro → LLM → `POST /notify` al cerebro → el cerebro lo redacta y lo envía por Telegram.

### 2.2 Usuario

Un único usuario, identificado por su chat ID de Telegram. Escribe sobre todo desde el móvil y en español.

### 2.3 Restricciones

- **Canal**: Telegram Bot API. Whatsapp queda descartado porque Meta prohíbe los chatbots de IA de propósito general en su API de empresa desde el 15/01/2026.
- **Lenguajes**: Python para el cerebor y Java/Spring Boot para el core.
- **Hardware**: mini PC doméstico siempre encendido (clase Intel N150, 16 GB de RAM recomendados), con Linux y Docker Compose.
- **Coste de APIs externas** (LLM y voz): 5€ al mes como máximo.
- **Zona horaria**: Europe/Madrid, fijada de forma explícita y no heredada del sistema.

### 2.4 Supuestos

- El mini PC tiene conexión a internet casi siempre; los cortes se tratan con fallos recuperables.
- El usuario solo habla con Ringo desde su cuenta de Telegram.

---

## 3. Requisitos

Todos los requisitos de esta sección son obligatorios para la v1.

### 3.1 Canal e interacción

| ID | Requisito |
| --- | --- |
| RF-01 | El sistema acepta mensajes de texto y notas de voz por Telegram. |
| RF-02 | Ringo responde en el mismo formato en que se le habla: texto con texto, nota de voz con nota de voz. |
| RF-03 | Toda la interacción es en lenguaje natural. No hace falta ningún comando. |
| RF-04 | El sistema solo atiende al chat ID configurado e ignora en silencio cualquier otro. |
| RF-05 | Antes de crear, modificar o borrar, Ringo muestra lo que va a hacer y pide confirmación. Solo actúa si la respuesta es afirmativa. |
| RF-06 | Las consultas no piden confirmación, porque no cambian datos. |
| RF-07 | Si una petición encaja con varios eventos. Ringo pregunta a cuál se refiere. |
| RF-08 | El idiomna de entrada y salida es el español. |

### 3.2 Eventos

| ID | Requisitos |
| --- | --- |
| RF-10 | Un evento tiene título y fecha obligatorios. Opcionales: hora de inicio, hora de fin, ubicación y una o varias categorías. |
| RF-11 | Se pueden crear eventos de todo el día, sin hora. |
| RF-12 | Se pueden crear eventos recurrentes con una regla de repetición (por ejemplo, todos lo martes a las 10:00). |
| RF-13 | Las categorías son libres: se crean para usarlas por primera vez. |
| RF-14 | Las taras con fecha se tratran como eventos y no tienen estado (hecha o pendiente). |
| RF-15 | Cualquier campo de un evento se puede modificar en lenguaje natural ("mueve el examen al 19"). |
| RF-16 | Un evento se puede borrar en lenguaje natural ("borra lo del dentista"). |
| RF-17 | Al modificar, mover o cancelar un evento recurrente, Ringo pregunta si es solo esa ocurrencia o toda la serie, y aplica el cambio a lo elegido. |
| RF-18 | Ringo responde consultas variadas sobre la agenda: eventos de un día, semana o mes ("¿qué tengo esta semana?"); búsqueda por contenido ("¿cuándo tengo el examen?"); disponibilidad enun día o franja ("¿tengo hueco el viernes a las 17:00?"). |

### 3.3 Recordatorios

| ID | Requisito |
| --- | --- |
| RF-20 | Un evento puede tener cero, uno o varios recordatorios. |
| RF-21 | Un recordatorio puede ser relativo al evento ("una semana antes") o una fecha y hora concretas. |
| RF-22 | Un evento no recurrente sin recordatorios explícitos recibe uno por defecto: el día anterior a las 09:00, también si el evento tiene hora. Los recordatorios explícitos sustituyen al por defecto. |
| RF-23 | Un recordatorio relativo sin hora se envía a las 09:00 del día resultante. |
| RF-24 | Los eventos recurrentes no tienen recordatorio salvo que se pida. El usuario elige cuándo salta (por ejemplo, a las 07:00 del mismo día) y se aplica a cada ocurrencia. |
| RF-25 | Cada recordatorio tiene un formato: texto, voz o ambos. Si no se indica, texto. |
| RF-26 | Al recibir un aviso, el usuario puede posponerlo ("recuérdamelo en una hora"). |
| RF-27 | Los avisos que no se enviaron porqwue el sistema estaba apagado se envían al arrancar, marcados como atrasados. |
| RF-28 | Modificar o borrar un evento actualiza o cancela sus recordatorios. |

### 3.4 Resúmenes

| ID | Requisitos |
| --- | --- |
| RF-30 | Hay tres tipos de resumenes: diario (7:00, eventos de ese día), semnanal (domingo a las 20:00, semana siguiente) y mensual (último día del mes a las 20:00, mes siguiente). |
| RF-31 | Todos están desactivados por defecto. El usuario los activa y desactiva por chat. |
| RF-32 | El usuario puede cambiar por chat el día, la hora y el formato (texto, vox o ambos) de cada resumen. |
| RF-33 | El resumen lo redacta la IA con comentarios, en el tono de Ringo. |
| RF-34 | Si el periodo no tiene eventos, no se envía nada. El usuario puede pedir un resumen en cualquier momento. |

### 3.4 Asistente Ringo

| ID | Requisito |
| --- | --- |
| RF-40 | El asistente se llama Ringo y habla como un colega cercano y de confianza. |
| RF-41 | Ringo solo trata temas de agenda. Si se le pregunta otra cosa, lo dice brevemente y reconduce la conversación. |
| RF-42 | Ringo recuerda los últimos mensajes de la conversación (unos 20, o las últimas 24 horas). Los datos de agenda siempre los consulta al core. |
| RF-43 | La voz de Ringo es masculina y con acento de España. |
| RF-44 | Ringo no inicia conversaciones. Solo escribe cuando el usuario le habla o cuando salta u recordatorio o resumen configurado. |

---

## 4. Requisitos no funcionales

| ID | Área | Requisito |
| --- | --- | --- |
| RNF-01 | Coste | El gasto en APIs externas (LLM, STT y TTS) no supera 5€ al mes. |
| RNF-02 | Coste | Al llegar al 80% del límite. Ringo avisa al usuario. |
| RNF-03 | Coste | Al llegar al 100%, Ringo deja de usar voz y de procesar mensajes nuevos con IA hasta llegar al mes siguiente. Los recordatorios siguen llegando en texto plano. |
| RNF-04 | Rendimiento | Una respuesta a texto tarda 2- 5 s; una respuesta a nota de voz, 5-10 s. |
| RNF-05 | Precisión | Los recordatorios y resúmenes se envían con un margen máximo de +- 1 minuto sobre su hora programada. |
| RNF-06 | Fiabilidad | Recordatorios y resúmenes se guradan en la base de datos y sobreviven a reinicios del sistema. |
| RNF-07 | Fiabilidad | Si el LLM o la API de voz fallan, Ringo avisa de que no puede procesar el mensaje y los recordatorios se envían en texto plano sin IA. |
| RNF-08 | Fiabilidad | Los servicios arrancan solos al encender el mini PC. |
| RNF-09 | Integridad | Ni el LLM ni el cerebro escriben en la base de datos directamente. Todo cambio pasa por la API del core, que valida los datos. |
| RNF-10 | Backups | La base de datos se copia automáticamente cada día en el propio mini PC. |
| RNF-11 | Seguridad | El token del bot y las claves de API van en variables de entorno, nunca en el repositorio. |
| RNF-12 | Seguridad | No se abren puertos en el router. Telegram se usa por long polling. |
| RNF-13 | Acceso remoto | El usuario puede administrar el mini PC desde fuera de su red mediante una VPN privada (por ejemplo, Tailscale). |
| RNF-14 | Privacidad | Se acepta que los mensajes y audios pasen por las APIs ecternas de LLM y de voz. |
| RNF-15 | Mantenibilidad | El cerebro y el core se comunican solo mediante una API REST documentada (OpenAPI), para poder cambiar uno sin tocar el otro. |

---

## 5. Fuera de alcance y decisiones pendientes

### 5.1 Fuera del alcance de la v1

- Varios usuarios.
- Otros canales: WhatsAPp, web o app propia.
- Panel web para ver el calendario.
- Sincronización con Google Calendar u Outlook.
- Charla general fuera de la agenda.
- Proactividad no configurada: sugerencias o detección de conflictos por iniciativa propia.
- Recordatrorios sin evento asociado.
- Tareas con estado (hecha o pendiente).
- Entrada por fotos o documentos.
- Otros idiomas aparte del español.
- Backups fuera del mini PC.

### 5.2 Decisiones

| Decisión | Estado | Resultado |
| --- | --- | --- |
| Estructura del repositorio | Cerrada | Mono repo (`core/`, `brain/`, `docs/`) |
| Proveedor y modelo de LLM | Pendiente | - |
| STT en local (faster whisper) o por API | Pendiente | - |
| Proveedor de TTS (voz masculina de España) | Pendiente | - |
| Base de datos: SQLite o PostgreSQL | Pendiente | - |
| Librería de Telegram: python-telegram-bot o aiogram | Pendiente | - |
| Build de Java: Maven o Gradle | Pendiente | - |
| Scheduler: `@Scheduled` o Quartz | Pendiente | - |
| Modelo de mini PC | Pendiente | - |

---

## 6. Investigación

El objetivo de esta sección es entender cada tecnología antes de usarla: qué problema resuelve, sus conceptos base y por qué las elegimos frente a las alternativas. Cada entrada sigue la misma plantilla:
> **Qué es** - una o dos frases. **Qué problema resuelve en Ringo** - dónde y para qué la usamos. **Conceptos clave** - los términos que hay que entender para usarla. **Alternativas** - qué otras opciones hay y en qué se diferencian. **Decisión** - qué usamos y por qué (si aplica). **Fuentes** - documentación oficial y artículos consultados.

Estado: sin empezar · en curso · entendido

### 6.1 Fundamentos transversales

| Tema | Fase | Estado |
| --- | --- | --- |
| HTTP, REST y JSON | F1 | sin empezar |
| OpenAPI / Swagger | F1 | sin empezar |
| Docker: imagen, contenedor, volumen y Dockerfile | F2 | sin empezar |
| Variables de entorno y gestión de secretos | F0 | sin empezar |
| Fechas y zonas horarias (UTC, offset, DST) | F1 | sin empezar |

### HTTP, REST y JSON

- **Qué es**:
- **Qué problema resuelve en Ringo**:
- **Conceptos clave**: métodos (GET, POST, PUT, PATCH, DELETE), códigos de estado, idempotencia, recursos y URLs.
- **Alternativas**: gRPC, colas de mensajes.
- **Decisión**:
- **Fuentes**:

### OpenAPI / Swagger

- **Qué es**:
- **Qué problema resuelve en Ringo**:
- **Conceptos clave**: especificación, schema, contract-first frente a code-first.
- **Alternativas**:
- **Decisión**:
- **Fuentes**:

#### Docker

- **Qué es**:
- **Qué problema resuelve en Ringo**:
- **Conceptos clave**: imagen, contenedor, capa, Dockerfile, volumen, puerto.
- **Alternativas**: instalar todo directamente en el sistema, máquinas virtuales.
- **Decisión**:
- **Fuentes**:

#### Docker Compose

- **Qué es**:
- **Qué problema resuelve en Ringo**:
- **Conceptos clave**: servicios, redes, `depends_on`, variables de entorno, políticas de reinicio.
- **Alternativas**:
- **Decisión**:
- **Fuentes**:

#### Variables de entorno y secretos

- **Qué es**:
- **Qué problema resuelve en Ringo**:
- **Conceptos clave**: `.env`, `.env.example`, por qué los secretos no van al repo.
- **Alternativas**:
- **Decisión**:
- **Fuentes**:

#### Fechas y zonas horarias

- **Qué es**:
- **Qué problema resuelve en Ringo**:
- **Conceptos clave**: UTC, offset, horario de verano (DST), fecha local frente a instante.
- **Alternativas**:
- **Decisión**:
- **Fuentes**:

### 6.2 Core (Java)

| Tema | Fase | Estado |
| --- | --- | --- |
| Spring Boot: IoC e inyección de dependencias | F1 | ⬜ |
| Arquitectura en capas: controller, service, repository | F1 | ⬜ |
| JPA / Hibernate | F1 | ⬜ |
| Flyway (migraciones) | F1 | ⬜ |
| SQLite frente a PostgreSQL | F1 | ⬜ |
| Maven frente a Gradle | F1 | ⬜ |
| `java.time` | F1 | ⬜ |
| Testing: JUnit 5 y Mockito | F1 | ⬜ |
| Scheduler: `@Scheduled` frente a Quartz | F4 | ⬜ |
| RRULE (RFC 5545) e ical4j | F5 | ⬜ |

### 6.3 Cerebro (Python)

| Tema | Fase | Estado |
| --- | --- | --- |
| uv y entornos virtuales | F2 | ⬜ |
| `async` / `await` y asyncio | F2 | ⬜ |
| Telegram Bot API y long polling | F2 | ⬜ |
| python-telegram-bot frente a aiogram | F2 | ⬜ |
| httpx (cliente HTTP asíncrono) | F2 | ⬜ |
| FastAPI o aiohttp (servidor para `/notify`) | F4 | ⬜ |
| LLM: tool calling y proveedor | F3 | ⬜ |
| Diseño del system prompt | F3 | ⬜ |
| STT: faster-whisper frente a API | F7 | ⬜ |
| TTS: proveedores con voz de España | F7 | ⬜ |
| ffmpeg y el formato OGG/Opus | F7 | ⬜ |

### 6.4 Infraestructura

| Tema | Fase | Estado |
| --- | --- | --- |
| Linux server básico y SSH con clave | F9 | ⬜ |
| Tailscale y VPN mesh | F9 | ⬜ |
| Backups de la base de datos | F9 | ⬜ |
| Elección del mini PC | F9 | ⬜ |

---

## 7. Historial de cambios

| Versión | Fecha | Cambios |
| --- | --- | --- |
| 0.1 | 2026-12-04 | SRS inicial e índice de investigación. |
