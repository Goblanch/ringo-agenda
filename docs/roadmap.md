# Ringo Agenda - Roadmap de implementación

> Versión 0.1 · 2026-12-04

Orden de implementación. Todo se desarrolla y prueba en el ordenador personal hasta el bloque 4, que lleva el sistema al mini PC.

## De un vistazo

```mermaid
flowchart LR
    subgraph B1["1 · Base"]
        F0["F0 Entorno"] --> F1["F1 Core"] --> F2["F2 Cerebro"] --> F3["F3 Agente LLM<br/>Hito: texto"]
    end
    subgraph B2["2 · Avisos"]
        F4["F4 Avisos<br/>Hito: te escribe"] --> F5["F5 Recurrentes"] --> F6["F6 Resúmenes"]
    end
    subgraph B3["3 · Voz y robustez"]
        F7["F7 Voz<br/>Hito: habla"] --> F8["F8 Costes y fallos"]
    end
    subgraph B4["4 · Despliegue"]
        F9["F9 Mini PC<br/>Hito: v1"]
    end
    F3 --> F4
    F6 --> F7
    F8 --> F9
```

Cada bloque termina en algo que puedes probar desde Telegram. No se empieza un bloque sin haber cerrado el hito del anterior.

---

## Bloque 1 - Base

Al terminar este bloque, Ringo apunta y consulta eventos por texto de punta a punta. Es el primer hito y valida la arquitectura entera antes de añadir avisos o voz.

### F0 · Entorno en el portátil

**Tecnologías:** Git, Docker, JDK 21, Maven o Gradle, Python 3.12, uv, IntelliJ IDEA y VS Code o PyCharm.

**Investigar**

- [x] Qué es Docker: imagen, contenedor y volumen.
- [x] Monorepo o un repo por servicio. **Decisión:** monorepo.
- [x] Gestores de dependencias: Maven frente a Gradle; uv frente a pip y venv.
- [x] Librería para el bot de telegram.

**Hacer**

- [x] Crear el repositorio y la estructura de carpetas `core/`, `brain/` y `docs/`.
- [x] Crear el bot con @BotFather y guardar el token en un `.env` que esté en el `.gitignore`.
- [x] Conseguir el chat ID de Telegram.

### F1 · Core mínimo (Java)ear

**Tecnologías:** Spring Boot 3, Spring Web, Spring Data JPA, base de datos (SQLite o PostgreSQL), Flyway, springdoc-openapi, JUnit 5.

**Investigar**

- [ ] Cómo arranca un proyecto Spring Boot: Spring Initializr, inyección de dependencias, capas controller → service → repository.
- [ ] JPA: entidades, repositorios y relaciones.
- [ ] Migraciones de esquema con Flyway: por qué no dejar que JPA cree las tablas.
- [ ] Fechas en Java: `LocalDateTime`, `ZonedDateTime` y la zona Europe/Madrid.
- [ ] Decidir la base de datos: SQLite o PostgreSQL.

**Hacer**

- [ ] Entidad `Event` con los campos del RF-10: título, fecha, horas, ubicación y categorías.
- [ ] Eventos de todo el día (RF-11).
- [ ] API REST: crear, listar por rango de fechas, buscar por texto, editar y borrar.
- [ ] Endpoint de disponibilidad: "¿tengo hueco el día X a la hora Y?" (RF-18).
- [ ] Documentación OpenAPI en `/swagger-ui`, que será el contrato con el cerebro.
- [ ] Tests de los servicios y endpoints.

### F2 · Cerebro mínimo (Python) + Docker Compose

**Tecnologías:** python-telegram-bot o aiogram, httpx, asyncio, Docker Compose.

**Investigar**

- [ ] `async` / `await` en Python.
- [ ] Comparar python-telegram-bot y aiogram, y elegir una.
- [ ] Dockerfile poara Java y Pythoin; `docker-compose.yml` con red interna entre servicios.

**Hacer**

- [ ] Bot con long polling que solo responde a tu chat ID (RF-04).
- [ ] Prueba sin IA: un mensaje tipo `/test` crea un evento fijo llamando al core por HTTP.
- [ ] Levantar core, cerebro y base de datos con un solo `docker compose up`.

### F3 · Agente con LLM - primer hito

**Tecnologías:** SDK del proveedor de LLM (Anthropic u OpenAI), tool calling.

**Investigar**

- [ ] Elegir proveedor y modelo según precio y calidad de tool calling (límite de 5€ al mes).
- [ ] Cómo funciona el tool calling: definir herramientas con JSON Schema y el bucle de petición → herramienta → respuesta.
- [ ] System prompt: personalidad de Ringo, alcance solo de agenda y fecha actual.
- [ ] Cómo guardar una acción pendiente de confirmar entre dos mensajes (RF-05).

**Hacer**

- [ ] Herramientas: `create_event`, `list_events`, `search_events`, `update_event`, `delete_event`, `check_availability`.
- [ ] Flujo de confirmación antes de crear, editar o borrar (RF-05); las consultas van sin confirmar (RF-06).
- [ ] Desambiguación cuando varios eventos encajan (RF-07).
- [ ] Historial de conversación de unos 20 mensajes o 24 horas (RF-42).
- [ ] Probar por chat: "el 18 tengo examen", "qué tengo esta semana?, "mueve el examen al 19".

---

## Bloque 2 - Avisos

Al terminar este bloque, Ringo escibe por su cuenta cuando toca: recordatorios, eventos recurrentes y resúmenes. Aquí está la lógica más delicada del proyecto: tiempo, zonas horarias y repeticiones.

### F4 · Recordatorios y scheduler - segundo hito

**Tecnologías:** Spring `@Scheduled` o Quartz (core), endpoint HTTP en el cerebro (FastAPI o aiohttp).

**Investigar**

- [ ] Comparar `@Scheduled` y Quartz: un sondeo de la base de datos cada minuto me basta para el +- 1 minuto (RNF-05).
- [ ] Cómo levantar un servidor HTTP dentro del cerebro sin bloquear el bot (mismo bucle `asyncio`).
- [ ] Cómo evitar enviar un aviso dos veces: marcar como enviado de forma atómica.

**Hacer**

- [ ] Entidad `Reminder` ligada a un evento: relativo o absoluto, formato y estado (pendiente, enviado, atrasado).
- [ ] Recordatorio por defecto: el día anterior a las 09:00 (RF-22); los relativos sin hora, a las 09:00 (RF-23).
- [ ] Scheduler que busca avisos vencidos y hace `POST /notify` al cerebro.
- [ ] Al arrancar, envía los avisos perdidos marcados como atrasados (RF-27).
- [ ] Posponer: "recuérdamelo en una hora" (RF-26).
- [ ] Al editar o borrar un evento, recalcular o cancelar sus avisos (RF-28).
- [ ] Herramientas nuevas del egente: `add_reminder`, `snooze_reminder`.

### F5 · Eventos recurrentes

**Tecnologías:** RRULE (RFC 5545) y una librería como ical4j o lib-recur.

**Investigar**

- [ ] El formato RRULE: `FREQ=WEEKLY;BYDAY=TU`-
- [ ] Ocurrencias: expandir la regla a un rango de fechas, en lugar de guardar cada repetición.
- [ ] Excepciones: cómo guardar "solo esta vez" (EXDATE y ocurrencias modificadas).

**Hacer**

- [ ] Regla de repetición en `Event` (RF-12) y expandirla en las consultas.
- [ ] Cancelar o mover una ocurrencia o toda la serie; Ringo pregunta cuál (RF-17).
- [ ] Recordatorios de recurrentes, solo si se piden y a la hora elegida (RF-24).

### F6 · Resúmenes

**Tecnologías:** las mismas del scheduler y el LLM.

**Investigar:**

- [ ] Prompt para un resumen comentado en el tono de Ringo.

**Hacer**

- [ ] Entidad `SummaryConfig`: tipo, activo, día, hora y formato. Todos desactivaedos por defecto (RF-31).
- [ ] Diario 07:00, semanal domingo 20:00 y mensual el último día a las 20:00 (RF-30).
- [ ] Configurar por chat: activar, desactivar y cambiar hora o formato (RF-32).
- [ ] Periodo sin eventos: no se envía nada; resumen bajo demanda (RF-34).

---

## Bloque 3 - Voz y robustez

Al terminar este bloque, Ringo habla y escucha, y el sistema sigue funcionando aunque falle la IA o se acabe el presupuesto. La voz va después de los avisos porque es una capa encima del texto: no cambia la lógica.

### F7 · Voz - tercer hito

**Tecnologías:** faster-whisper o una APO de STT, una API de TTS (OpenAI TTS, ElevenLabs y otra), ffmpeg.

**Investigar**

- [ ] STT en local o por API: velocidad de faster-whisper en tu portátil, como referencia para el mini PC.
- [ ] Proveedores de TTS con voz masculina de España y su precio por carácter.
- [ ] Formato de las notas de voz de Telegram: OGG/Opus, y cómo convertir con ffmpeg.

**Hacer**

- [ ] Recibir una nota de voz, descargarla y transcribirla.
- [ ] Responder en el mismo formato en que se le habla (RF-02).
- [ ] Generar el audio y enviarlo como nota de voz.
- [ ] Formato texto, voz o ambos en recordatorios y resúmenes (RF-25).

### F8 · Costes y tolerancia a fallos

**Tecnologías:** logging estructurado (SLF4J en Java, `logging` en Python), contadorews de uso de la base de datos.

**Investigar**

- [ ] Cómo leer los tokens y caracteres consumidos en cada respuesta de las APIs y psarlos a euros.
- [ ] Reintentos con espera creciente (backoff) y timeouts en httpx y en Spring.

**Hacer**

- [ ] Registro del gasto mensual: aviso al 80% y modo sin IA al 100% (RNF-01 a RNF-03).
- [ ] Si falla el LLM o la voz, avisar al usuario y enviar los recordatorios en texto plano (RNF-07).
- [ ] Comprobar que un mensaje de otro chat ID se ignora (RF-04).
- [ ] Logs suficientes para entender qué pasó cuando algo falla.

---

## Bloque 4 - Despliegue en el mini PC

Al terminar este bloque, Ringo vive en casa 24/7 y se administra desde fuera. Como todo corre ya en Docker Compose desde F2, mudarse al mini PC es copiar el proyecto y el `.env` y levantarlo.

### F9 · Mini PC y puesta en producción - versión 1

**Tecnologías:** Debian o Ubuntu Server, SSH, Docker Engine, Docker Compose, Tailscale, cron o un temporizador de systemd.

**Investigar**

- [ ] Elegir y comprar el mini PC (decisión pendiente del SRS).
- [ ] Instalar Linux sin escritorio y entrar por SSH con clave, no con contraseña.
- [ ] Tailscale: qué es una VPM mesh y cómo da acceso desde fuera sin abrir puertos (RNF-13)
- [ ] Políticas de reinicio de Docker (`restart: unless-stopped`) para el arranque automático (RNF-08).
- [ ] Cömo hacer un backup consistente de la base de datos elegida.

**Hacer**

- [ ] Instalar el sistema, Docker y Tailscale.
- [ ] Desplegar con `docker compose up -d` y las variables del entorno de producción.
- [ ] Backup diario automático de la base de datos en el propio mini PC (RNF-10).
- [ ] Prueba de fuego: apagar el mini PC con un aviso pendiente, encenderlo y comprobar que llega marcado como atrasado (RF-27).
- [ ] Una semana de uso real antes de dar la v1 por cerrada.
