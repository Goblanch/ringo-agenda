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
| Build de Java: Maven o Gradle | Cerrada | Maven ([maven vs gradle](#maven-vs-gradle)) |
| Gestor de paquetes Python: pip o uv | Cerrada | uv ([pip vs uv](#pip-vs-uv)) |
| Librería de Telegram: python-telegram-bot o aiogram | Cerrada | python-telegram-bot ([Librería de Telegram](#librería-de-telegram)) |
| Proveedor y modelo de LLM | Cerrada | Haiku 5.5, Anthropic ([LLM y tool calling](#llm-claude-haiku-55-y-tool-calling)) |
| STT en local (faster whisper) o por API | Pendiente | - |
| Proveedor de TTS (voz masculina de España) | Pendiente | - |
| Base de datos: SQLite o PostgreSQL | Cerrada | [PostgreSQL](#base-de-datos-postgresql) |
| Scheduler: `@Scheduled` o Quartz | Pendiente | - |
| Modelo de mini PC | Cerrada | Ryzen 5, 16GB RAM ampliables hasta 64 y 512GB SSD (Geekom) |

---

## 6. Investigación

El objetivo de esta sección es entender cada tecnología antes de usarla: qué problema resuelve, sus conceptos base y por qué las elegimos frente a las alternativas.

### HTTP

Protocolo que mueve los mensajes por la red. Son un conjunto de reglas que permiten que los navegadores (o cualquier app) pida y rteciba información de un servidor en internet, como webs, imágenes o datos.

Funciona en tres pasos:

1. **Petición (Request):** el cliente (por ejemplo, el navegador) envía un mensaje al servidor pidiendo algo en concreto, como abrir una dirección.
2. **Procesamiento:** el servidor recibe la petición, busca el recurso o ejecuta la lógica necesaria y prepara el resultado.
3. **Respuesta (Response):** el servidor devuelve un mensaje al cliente con un código que indica si todo fue bien junto con el contenido solicitado.

### REST

REST (Representational State Transfer) es un estili de arquitectura de software que define un conjunto de reglas para diseñar servicios web (APIs) sencillos, escalables y fáciles de mantener sobre protocolos como HTTP.

Para que una API se considere RESTful, debe cumplir las siguientes restricciones:

1. **Cliente-servidor:** la interfaz de usuario (cliente) y el almacenamiento de datos (servidor) están separados; cada uno puede evolucionar por su cuenta.
2. **Sin estado (Stateless):** el servidor no guarda información de sesiones anteriores. Cada petición debe incluir todos los datos necesarios para entenderse.
3. **Cacheable:** las respuestas deben indicar si pueden guardarse en caché o no para mejorar la velocidad y ahorrar recursos.
4. **Interfaz uniforme:** todo se organiza alrededor de recursos identificados por URLs claras (ej: `productos/15`) y se manipula usando los métodos estándar de HTTP (`GET`, `POST`, `PUT`, `DELETE`).
5. **Sistema en capas:** el cliente no necesita saber si habla directamente con el servidor final o con un intermediario (como un balanceador de carga).
6. **Código bajo demanda (opcional):** el servidor puede enviar código ejecutable (como JS) al cliente para ampliar su funcionalidad temporalmente.

### JSON

JSON (JavaScript Object Notation) es un formato de texto ligero y fácil de leer diseñado para almacenar e intercambiar datos entre un cliente y un servidor, siendo hoy el estándar habitual para APIs HTTP REST.

**En este proyecto:** el protocolo HTTP es necesario porque tanto el `core` como el `brain` se comunican bidireccionalmente a traves de APIs REST. El `core` expone una API para realizar acciones del `Scheduler` y el `brain` expone un endopoint `notify` para que el `core` notifique cuando hay algún evento, recordatorio, resumen u ocurrencia.

### OpenAPI / Swagger

OpenAPI es un estándar abierto para describir y documentar cómo funciona una API REST mediante un archivo estructurado (escrito en JSON o YAML) que tanto las personas como las máquinas pueden leer. Este archivo incluye:

- **Rutas (endpoints) y métodos:** qué URLs existen y que verbos HTTP aceptan (ej. `GET/usuarios`).
- **Parámetros y cuerpos de petición:** qué datos espera recibir la API y en qué formato (por ejemplo, un objeto JSON con ciertos campos obligatorios).
- **Respuestas posibles:** qué códigos HTTP devuelve (`200`, `400`, `404`) y cómo es la estructura del JSON de cada respuesta.
- **Autenticación:** cómo debe identificarse el cliente (API Key, tokens Bearer, OAuth, etc).

Por otro lado, Swagger es un conjunto de herramientas de software diseñadas para ayudarte a escribir, probar y generar código alrededor de archivos escritos bajo el estándar OpenAPI. Generalmente, lo que más se usa es Swagger UI, que es una herramienta que toma un archivo OpenAPI y lo convierte automáticamente en una web interactiva donde puedes leer la documentación y probar peticiones HTTP en vivo desde el navegador.

**En este proyecto:** con la librería springdoc-openapi en el core pasa esto:

1. Springdoc lee los controllers de Spring y genera el archivo OpenAPI automáticamente a partir del código.
2. El propio core sirve Swagger UI en `/swagger-ui.html`. Es una página más de la aplicación, sin servidor extra.
3. Si cambiamos un endopoint, la documentación se actualiza sola al reiniciar.

Entonces en el proyecto me sirve para:

- Probar el core sin tener aún el cerebro.
- Contrato con el cerebro: cuando programe el cliente en Python, puedo mirar ahí qué espera cada endpoint.
- Documentación: la API queda autodocumentada.

### Maven vs Gradle

Son herramientas de build de Java y se encargan de:

1. **Gestionar dependencias:** declaras "quiero Spring Web, versión X" y te descarga la librería y todas las que necesita ella.
2. **Compilar, ejecutar los tests y empaquetar** el proyecto en un `.jar` ejecutable, que es lo que metemos en Docker.
3. **Dar una estructura estándar** de carpetas (`src/main/java`, `src/test/java`...) que cualquier IDE entiende.

La diferencia radica principalmente en cómo se configuran. Maven se configura con un archivo XML (`pom.xml`) declarativo y rígido. Describes qué es el proyecto y sigue un ciclo fijo. Está muy extendido en empresas y backedn Spring. Por otro lado Gradle se configura con código (Kotlin o Groovy), lo que permite que puedas meter lógica en el script del build. Es más rápido en proyectos grandes (caché, builds incrementales) y está extendido en Android (por defecto) y en proyectos modernos o grandes.

**En este proyecto:** usaré Maven porque el core es un proyecto pequeño de un solo módulo, así que la ventaja de velocidad de Gradle no se nota. Además está extendido y al ser rígido, hay una sola forma de hacer las cosas, lo cual me quita carga de trabajo y me deja centrarme en aprender Spring.

### pip vs uv

Ambos son gestores de paquetes, pero uv además es un gestor de dependencias moderno que sustituye a pip, venv, pyenv y pip-tools a la vez.

Problemas del flujo con pip + venv:

- Te tienes que acordar de activar el entorno, si no, lo instalas en el Python global.
- `requirements.txt` se mantiene a mano. Mezcla lo que pides con las dependencias de tus dependencias y no se distinguenm unas de otras. Si quieres eliminar una dependencia, tienes que ver cuáles añadía adicionalmente y eliminarlas también a mano.

uv, por su parte:

- Guarda las dependencias que pides en un archivo `pyproject.toml`.
- En otro archivo `uv.lock` se guardan las versiones exactas de todo, incluidas dependencias indirectas. Así el proyecto se instala igual en mi máquina como en el mini PC.
- Crea y gestiona el `.venv` solo, y también descarga la versión de Python que pida el proyecto.
- Es entre 10 y 100 veces más rápido que pip (está escrito en Rust).

**En este proyecto:** usaré uv por su reproducibilidad. Así obtengo el mismo resultado en mi máquina, Docker y el mini PC sin esfuerzo.

### Docker

**Docker:** herramienta para empaquetar una aplicación junto a todo lo que necesita para funcionar en una unidad aislada llamada contenedor. Ese contenedor se ejecuta igual independientemente de la máquina, siempre que tenga Docker. A diferencia de una máquina virtual, no lleva un SO completo. Comparte el núcleo del sistema anfitrión y por eso es ligero y arranca en segundos.

**Imagen:** es la plantilla de solo lectura de la cual se crean los contenedores. Contiene el sistema base, las dependencias, el código de la aplicación y el comando con el que se arranca. Se costruye a partir de un Dockerfile, un archivo de instrucciones paso a paso, y está formada por capas que Docker reutiliza para que construirla de nuevo sea más rápido (cache).

**Contenedor:** es una imagen en ejecución. Un proceso aislado con su propio sistema de archivos, red y variables de entorno. Es efímero; si se borra, todo lo que escribió dentro se pierde.

**Volumen:** es un espacio de almacenamiento gestionado por Docker que vive fuera del contenedor y se monta dentro de él en una ruta concreta. Sirve para guardar los datos que tienen que sobrevivir aunque el contenedor se borre o se recree, por ejemplo, al actualizar la aplicación. En este proyecto, la base de datos debe guardar sus datos en un volumen.

**En este proyecto:** necesitamos un contenedor para el core en Java, el cerebro en Python y para la base de datos. Usar Docker me permite asegurar que la aplicación siempre funciona independientemente de la máquina y de la versiones que tenga instaladas (por ejemplo el Python que tenga la máquina). Además, con Docker Compose, puedo describir los tres contenedores en un solo archivo, `docker-compose.yml`: qué imagen usa cada uno, sus variables de entorno, sus volúmenes, el orden de arranque y si se reinician solos. Con un único comando se levanta o se para todo el sistema.

Además, Compose crea automáticamente una red interna en la que los servicios se encuentran por su nombre: el cerebro llama al core simplemente como `http://core:8080`.

### Librería de Telegram

Voy a usar `python-telegram-bot` porque necesito muy poco de Telegram y `aiogram` tiene una estructura más compleja de framework. Además, la primera está ampliamente documentada y como estoy aprendiendo `asyncio` a la vez, me ayuda.

### Spring Initializr

Es una herramienta que genera un proyecto ya configurado: el pom.xml de Maven, el Maven Wrapper (mvnw), la estructura de carpetas, la clase principal y un test vacío.

IntelliJ IDEA lo integra en File > New > Project > Spring Boot. Es la misma herramienta con otra interfaz. Solo genera el esqueleto, no escribe la aplicación.

Las dependencias se añaden como starters (spring-boot-starter-webmvc, spring-boot-starter-data-jpa, spring-boot-starter-validation...), que agrupan librerías compatibles entre sí. El spring-boot-starter-parent fija las versiones de todo, y por eso las dependencias del pom no llevan versión.

### Bean en Spring

Un bean es un objeto que crea y gestiona Spring, en lugar de crearlo con new.

Al arrancar, Spring busca las clases marcadas con @Service, @RestController, @Repository, @Component o @Configuration, crea una instancia de cada una y las guarda en su contenedor. Cada una de esas instancias es un bean. Cuando una clase necesita otra, Spring busca en el contenedor del bean ese tipo y se lo pasa por el constructor.

Por defecto, de cada bean hay una instancia para toda la aplicación (singleton).

### Arranque e inyección de dependencias en Spring

El punto de entrada es la clase anotada con @SpringBootApplication, cuyo método main llama a SpringApplication.run(...). Esa anotación junta tres:

- @Configuration: la clase puede declarar beans.
- @ComponentScan: Spring busca las clases anotadas (@RestController, @Service, @Repository, @Configuration) en el paquete de la clase principal y en sus subpaquetes. Una clase fuera de ese paquete no se detecta.
- @EnableAutoConfiguration: Spring configura automáticamente lo que encuentra en el classpath (Tomcat en el puerto 8080, la conexión a la base de datos, Jackson para el JSON, ...). Todo se puede ajustar en application.properties.

Cada clase detectada se convierte en un bean, una instancia gestionada por el contenedor de Spring (por defecto, una sola para toda la aplicación).

Si un bean necesita otro, lo pide como parámetro en su constructor y Spring se lo pasa (inyección por constructor). Nunca se hace un new. Con un único constructor no hace falta @Autowired, y el campo puede ser final. Para objetos que no son clases propias se usan métodos anotados con @Bean dentro de una clase @Configuration.

### Capas controller, service y repository

- Controller (@RestController): traduce entre HTTP y Java. Define las rutas, lee los parámetros, valida la entrada con @Valid y decide el código de estado. No contiene lógica de negocio.
- Service (@Service): contiene la lógica de negocio y gestiona las transacciones con @Transactional. Lanza excepciones de dominio sin saber nada de HTTP.
- Repository: da acceso a los datos. Spring Data genera la implementación, incluidas las consultas que se deducen del nombre del método como findByStatus.

Cada capa conoce solo la siguiente, y se conectan entre sí por inyección de dependencias. Hacia fuera viajan DTOs (records), y hacia la base de datos, entidades (@Entity): la entidad nunca se expone directamente en la API, Los errores se traducen a respuestas HTTP en un único sitio, con @RestControllerAdvice y ProblemDetail.

Separarlo así permite probar cada capa por separado (el service con un repositorio simulado o mock) y reutilizar la lógica de negocio con otra entrada distinta de HTTP.

### Migraciones de esquema: Flyway

**Problema:** el esquema es la estructura de la base de datos: qué tablas hay, qué columnas tiene cada una, que tipo, etc. Ese esquema cambia con el tiempo. Hoy creamos la tabla `events` y en F4 añado la tabla `reminders`. Cada cambio tiene que reflejarse en la base de datos **sin perder los que ya están.**

Una opción es que JPA/Hibernate cree las tablas, ya que Hibernate puede mirar tus entidades (`@Entity class Event`) y generar las tablas solo, con una propiedad de configuración:

```properties
spring.jpa.hibernate.ddl-auto=update
```

Es muy cómodo para empezar, pero tiene problemas serios en cuanto hay datos reales:

- Al renombrar una columna, Hibernate no lo entiende así y crea una columna nueva vacía y deja la anterior abandonada.
- No borra ni modifica bien: no elimina columnas, y los cambios de tipo los hace a medias o no los hace.
- No puede migrar datos.
- No hay historial de cambios.
- Es impredecible ya que el resultado depende del estado en el que estuviera la base de datos.

La solución es usar **Flyway** para las migraciones. Escribes cada cambio del esquema como un **script SQL numerado**, que va en el repo junto al código.

```text
core/src/main/resources/db/migration/
├── V1__create_events.sql
├── V2__create_reminders.sql
└── V3__add_rrule_to_events.sql
```

Al arrancar el core, Flyway:

1. Mira una tabla interna suya (`flyway_schema_history`) para saber qué scripts se aplicaron ya.
2. Ejecuta solo los nuevos, en orden.
3. Apunta cada uno como aplicado, junto con un *checksum* (una huella del contenido). Si alguien modifica un script ya aplicado, Flyway se da cuenta y da error.

### Base de datos PostgreSQL

Motivos:

- **Fechas y horas correctas.** PostgreSQL tiene el tipo `timestamptz`, que guarda instantes exactos y encaja directamente con `Instant` de Java. Es justo lo que necesitan los recordatorios. SQLite no tiene tipos de fecha nativos: las guarda como texto o números y la conversión queda en manos de la aplicación.
- **Soporte de primera en el ecosistema Spring.** Hibernate, Flyway y Spring Boot soportan PostgreSQL de serie. SQLite necesita un dialecto de Hibernate de la comunidad y tiene limitaciones con `ALTER TABLE` que complican las migraciones.
- **Concurrencia segura en el scheduler.** Con `SELECT … FOR UPDATE SKIP LOCKED` se reserva cada recordatorio vencido de forma atómica, lo que evita enviar un aviso dos veces si coinciden dos ejecuciones del scheduler.
- **Backups consistentes.** `pg_dump` hace una copia coherente con la base de datos en marcha, sin pararla (RNF-10).
- **Reutilizable.** Una sola instancia en el mini PC puede servir a varios proyectos, cada uno con su propia base de datos.
- **Estándar del sector.** Es la base de datos relacional open source más usada en backend: aprenderla aporta valor al portfolio y la experiencia es transferible.

Costes asumidos:

- Un contenedor más en Docker Compose y unos 100–300 MB de RAM.
- Más configuración inicial que SQLite: usuario, contraseña y volumen para los datos.

### LLM: Claude Haiku 5.5 y tool calling

Ringo usa un modelo de lenguaje (LLM) para entender lo que le dices en lenguaje natural, decidir qué hacer con ello y redactar respuestas, los recordatorios y los resúmenes con su personalidad. El modelo elegido es **Claude Haiku 5.5**, de Anthropic, al que el cerebro accede a través de su API con el SDK oficial de python (`anthropic`).

La API no tiene memoria: cada llamada es independiente. Por eso, en cada petición el cerebro envía todo el contexto necesario: el *system prompt* con las instrucciones fijas (quién es Ringo, cómo habla y la fecha y hora actuales en Madrid, ya que el modelo no tiene reloj), el historial reciente de la conversación y la lista de herramientas disponibles. El coste se calcula por *tokens*, pequeños fragmentos de texto, tanto de lo que se envía como de lo que el modelo genera.

La pieza clave es el **tool calling**. El modelo nunca ejecuta acciones por sí mismo: solo decide qué herramientas usar y con qué datos. Cada herramienta (`create_event`. `list_events`, etc.) se define con un nombre, una descripción en texto que el modelo lee para saber cuándo usarla y un esquema JSON que describe sus parámetros. El funcionamiento es un bucle:

1. El cerebro envía tu mensaje junto con las herramientas.
2. Si el modelo necesita hacer algo, en lugar de responder con texto devuelve una petición de herramienta con sus argumentos (por ejemplo, `create_event` con el título y fecha).
3. El cerebro ejecuta esa acción llamando al core y devuelve el resultado al modelo.
4. El modelo responde con texto o pide otra herramienta, y el bucle se repite hasta que da la respuesta final.

Como la ejecución depende del cerebro y no del modelo, la confirmación antes de crear, modificar o borrar (RF-05) es lógica propia: cuando el modelo pide una acción que cambia datos, el cerebro la guarda como pendiente, pregunta y solo la ejecuta tras una respuesta afirmativa.

**Por qué Haiku 5.5**. Es un modelo pequeño y rápido, con buen rendimiento en tool calling, y el más barato de los comparados (GPT-5.4 mini de OpenAI y Gemini Flash de Google): 0,10$ por millón de tokens de entrada y 0,50$ de salida. Con una estimación generosa de 20 interacciones al día, el coste ronda 1$ al mes, lo que deja casi todo el presupuesto de 5€ para la voz. Además, el *prompt caching* abarata todavía más la parte del mensaje que se repite en cada llamada (system prompt y herramientas).

**Decisión de diseño**. El acceso al LLM se define en el cerebro mediante una interfaz propia, que describe qué operaciones necesita Ringo del modelo, y una implementación concreta para Claude Haiku 5.5. El resto del código depende solo de la interfaz, de modo que cambiar de proveedor, probar un modelo local o usar una implementación falsa en los tests solo requiere sustituir la implementación.

### Scheduler: `@Scheduled` frente a Quartz

Los recordatorios obligan al core a actuar por su cuenta, en un momento concreto y sin que nadie le llame. Para eso hace falta un scheduler.

**`@Scheduled`** viene incluido en Spring. Se activa con `@EnableScheduling` y se anota un método para que Spring lo ejecute solo, en un hilo propio, cada cierto tiempo (`fixedRate`, `fixedDelay`) o a horas concretas con una expresión `cron`. No guarda ningún estado: si la aplicación está apagada, el método no se ejecuta.

**Quartz** es una librería de planificación completa. Cada tarea es un *job* con su *trigger*, guardados en la base de datos de sus propias tablas. Permite disparar al segundo exacto, define políticas para los disparos perdidos y puede funcionar en clúster con varias instancias.

**Decisión de diseño:** `@Scheduled` con la expresión `cron = "0 * * * * *"`, que se ejecuta en el segundo 0 de cada minuto y consulta los recordatorios pendientes cuyo momento de envío ya ha pasado.

- Los recordatorios se guardan en nuestra propia tabla con su momento de envío, así que no necesitamos que el scheduler guarde nada. Al arrancar, la misma consulta encuentra los avisos que vencieron con el core apagado (RF-27).
- Con Quartz, cada recordatorio existiría dos veces, en nuestra tabla y como trigger en las suyas, y habría que sincronizarlos cada vez que se edita o borra un evento (RF-28).
- Los avisos caen siempre en minutos exactos, así que comprobarlos cada minuto cumple de sobra la precisión de +-1 minuto (RNF-05).
- El clúster y la precisión al segundo de Quartz no hace falta: Ringo tiene un solo usuario y una sola instancia.
- El coste es una consulta por minuto sobre una tabla pequeña, con un índice sobre el estado y el momento de envío.

### Servidor HTTP en el cerebro

El core decide cándo toca un aviso, pero quien habla con Telegram es el cerebro: tiene el token del bot y el aviso debe escribirlo Ringo con su personalidad (y en la F7, con su voz). Por eso el core avisa al cerebro con `POST /notify`, y el cerebro tiene que ser también un servidor HTTP.

Se descartaron tres alternativas: que el core escriba directamente a Telegram, porque duplicaría la integración en Java y los avisos no pasarían por Ringo; que el cerebro pregunte al core cada minuto, porque sería un segundo sondeo encima del scheduler; y una cola de mensajes, porque es demasiado para dos servicios y un solo usuario.

**El problema: no bloquear el bot.** El bot funciona con `asyncio`, que usa un bucle de eventos en un solo hilo. Las tareas se turnan: cada vez que una espera algo con `await`, cede el control y el bucle atiende a otra. Un servidor bloqueante (Flask, o uvicorn con `uvicorn.run()`) se quedaría con el bucle y el bot dejaría de recibir mensajes. Hace falta un servidor asíncrono que se ejecute como una tarea más dentro del mismo bucle.

**FastAPI** valida las peticiones con modelos de Pydantic y genera documentación OpenAPI automática. Necesita el servidor uvicorn, que, igual que python-telegram-bot, quiere controlar el arranque, el apagado y las señales del proceso, y eso complica que convivan.

**aiohttp** es una librería asíncrona de cliente y servidor y HTTP. Su servidor se arranca sin bloquear dentro de un bucle que ya existe (`AppRunner` y `TCPSite`) y se para con `runner.cleanup()`.

**Decisión de diseño:** aiohttp, arrancando en el hook `post_init` de python-telegram-bot y parado en `post_shutdown`. Solo habrá un endpoint con pocos campos, así que la validación y la documentación de FastAPI no compensan la dificultad de integrarlo.

**Seguridad:** el endpoint permite hacer que Ringo escriba, así que su puerto no se publica en Docker: solo el core puede llamarlo, por la red interna de Compose. En desarrollo escucha solo en `localhost`.

### Evitar enviar un aviso dos veces

Un aviso podría enviarse dos veces en tres casos: si dos instancias del core trabajan contra la misma base de datos (por ejemplo, la de Docker y la del IDE a la vez); si el core se cae después de enviar el aviso pero antes de marcarlo como enviado; o si el cerebro tarda en responder y el core repite la petición.

El primer caso es una condición de carrera del tipo *comprobar y luego actuar*: si se consulta qué avisos están pendientes y después se marcan como enviados, dos procesos pueden ver el mismo aviso pendiente entre ambos pasos. Para evitarlo, comprobar y marcar tienen que ser una sola operación atómica.

**Opciones estudiadas:**

- **`UPDATE` condicional:** `UPDATE ... SET status = 'SENDING' WHERE id = ? AND status = 'PENDING'`. PostgreSQL ejecuta la sentencia de forma atómica y devuelve cuántas filas ha cambiado: si es una, el proceso ha reclamado el aviso; si es cero, otro se le adelantó.
- **`SELECT ... FOR UPDATE SKIP LOCKED`:** bloquea las filas dentro de una transacción y los demás procesos se las saltan. Obliga a mantener la transacción abierta durante la llamada HTTP al cerebro.
- **Bloqueo optimista con `@Version`:** JPA comprueba al guardar que nadie haya cambiado la fila y, si alguien lo hizo, lanza una excepción. El conflicto se detecta al final, por la excepción, y no al reclamar el aviso.

Entre dos servicios conectados por red no se puede garantizar que un mensaje llegue exactamente una vez. Hay que elegir entre *como mucho una vez*, con el riesgo de perder avisos, y *al menos una vez*, con el riesgo de repetirlos. Para una agenda, un aviso repetido es una molestia y uno perdido puede ser un examen olvidado.

**Decisión de diseño:** `UPDATE` condicional con un estado intermedio `SENDING`, garantizando que cada aviso se envía al menos una vez.

1. El scheduler reclama cada aviso vencido con `PENDING → SENDING`. Si no cambia ninguna fila, lo ignora.
2. Llama a `POST /notify` en el cerebro.
3. Si el envío funciona, `SENDING → SENT`. Si falla, `SENDING → PENDING`, y se reintenta en la siguiente ejecución.
4. Al arrancar, los avisos que se quedaron en `SENDING` vuelven a `PENDING`. Puede repetirse alguno, lo cual se acepta por ser un caso poco frecuente.

---

## 7. Historial de cambios

| Versión | Fecha | Cambios |
| --- | --- | --- |
| 0.1 | 2026-12-04 | SRS inicial e índice de investigación. |

---

## 7. Modelo de datos

### 7.1 `events`

| Columna | Tipo PostgreSQL | Nulo | Por qué |
| -------------- | ----------------------- | --- | ---- |
| `id` | `BIGINT` autogenerado | No | Identificador único |
| `title` | `VARCHAR(200)` | No | Obligatorio (RF-10) |
| `event_date` | `DATE` | No | Fecha de pared `LocalDate` |
| `start_time` | `TIME` | Sí | Hora de pared (`LocalTime`). Si es nula, el evento es de todo el día (RF-11) |
| `end_time` | `TIME` | Sí | Opcional |
| `location` | `VARCHAR(200)` | Sí | Opcional |
| `created_at` | `TIMSTAMPZ` | No | Cuándo se creó (`Instant`). |
| `updated_at` | `TIMESTAMPZ` | No | Cuándo se modificó por última vez |

#### Decisiones

- **Evento de todo el día sin columna propia.** Un evento es de todo el día si `start_time` es nula (RF-11). Una columna `all_day` duplicaría información y permitiría estados contradictorios, como `all_day = true` con una hora de inicio. En Java se expone como un método derivado, `isAllDay()`, que no se guarda en la base de datos.
- **Identificador `BIGINT` autoincremental.** Es más legible al consultar y depurar (`id = 42`), ocupa menos (8 bytes frente a 16 de un UUID) y hace los índices más eficientes. Las ventajas de UUID (generar IDs sin coordinarse con la base de datos, no exponer cuántos registros hay) no aplican a un sistema con un solo usuario y una sola base de datos.
- **Reglas de integridad en la propia base de datos.** Se validan con restricciones `CHECK`, además de en Java, para que ningún dato inválido pueda guardarse aunque llegue por otra vía:
- No puede haber `end_time` sin `start_time`.
- Si hay `end_time`, debe ser posterior a `start_time`.

#### Restricciones

| Nombre | Regla |
| --- | --- |
| `chk_events_and_requires_start` | `end_time IS NULL OR start_time IS NOT NULL` |
| `chk_events_end_after_start` | `end_time IS NULL OR end_time > start_time` |

---

## 8. Reglas de negocio

### 8.1 Disponibilidad (RF-18)

Responde a preguntas como "¿tengo hueco el viernes a las 17:00?".

**Endpoint:** `GET /events/availability?date={fecha}&start={hora}&end={hora}`

**Respuesta:**

- `available`: si la franja está libre.
- `conflicts`: eventos con hora que se solapan con la franja.
- `allDayEvents`: eventos de todo el día de esa fecha, que se informan pero no bloquean.

**Reglas:**

| Regla | Decisión | Motivo |
| --- | --- | --- |
| Franja consultada | `start` y `end` obligatorios; `end` posterior a `start` | El core no supone duraciones; el LLM la deduce de la conversación o la pregunta |
| Evento sin hora de fin | Se considera que dura 1 hora desde su inicio | Un evento real no dura cero minutos; 1 h es una aproximación razonable |
| Evento de todo el día | No bloquea; se devuelve en `allDayEvents` | El sistema no distingue una entrega de un viaje: es el LLM quien lo interpreta y lo menciona |
| Solapamiento | Dos franjas `[inicioA, finA)` y `[inicioB, finB)` se solapan si `inicioA < finB` y `inicioB < finA` | Intervalos semiabiertos: un evento que termina a las 17:00 no choca con una franja que empieza a las 17:00 |

**Limitación asumida:** la duración supuesta de 1 hora puede hacer que un evento sin hora de fin cerca de la medianoche (por ejemplo, a las 23:30) se extienda más allá de las 23:59. Se acepta en la v1.

### 8.2 Confirmación de acciones (RF-05)

Ringo nunca crea, modifica ni borra datos sin una confirmación explícita del usuario. El modelo de lenguaje solo propone acciones; quien decide si se ejecuta es el cerebro.

Cuando el modelo pide una herramienta que cambia datos (`create_event`, `update_event` o `delete_event`), el cerebro no la ejecuta. La guarda como **acción pendiente**, con la herramienta, sus argumentos y el momento en que se creó, y responde al modelo que está pendiente de confirmación. Las herramientas de consulta, como listar, buscar o comprobar disponibilidad, se ejecutan directamente, porque no cambian nada (RF-06).

Para pedir la confirmación, el cerebro genera un resumen de la acción **a partir de los argumentos**, no con palabras del modelo. Por ejemplo: *"Voy a crear: Examen de Estadística · jueves 18 dic · todo el día"*. Así, lo que el usuario confirma es exactamente lo que se ejecutará. Debajo del resumen se muestran dos botones de Telegram: "Sí" y "No".

- **Al pulsar "Sí"**, el cerebro ejecuta la acción llamando al core y comunica el resultado.
- **Al pulsar "No"**, la acción se descarta.
- **Si el usuario escribe o habla en lugar de pulsar**, por ejemplo "sí, pero ponlo a las 11", el mensaje se trata como una petición nueva: la acción se descarta y el modelo propone una nueva con la correción, que vuelve a necesitar confirmación. Así se puede rectificar con lenguaje natural sin renunciar a la seguridad de los botones.

**Reglas:**

| Regla | Decisión | Motivo |
| - | - | - |
| Dónde se guarda | En memoria del cerebro, por chat (`chat_data` de python-telegram-bot) | Es un estado breve; perderlo en un reinicio solo obliga a repetir la petición |
| Cuántas a la vez | Una sola; una nueva sustituye al anterior | Evita confirmar por error algo que ya no se quería |
| Caducidad | 10 minutos | Un "Sí" pulsado mucho después no debe ejecutar algo olvidado |
| Botones antiguos | Cada acción tiene un identificador que viaja en el botón; si no coincide con la pendiente actual o ha caducado, no se ejecuta nada y se avisa | Pulsar el botón de un mensaje viejo no puede ejecutar otra acción distinta |

**Por qué botones y no lenguaje natural.** Con botones, el código sabe con certeza qué ha elegido el usuario, sin depender de la interpretación del modelo y sin gastar una llamada al LLM. Si la confirmación dependiera solo del modelo, existiría el riesgo de que ejecutara una acción sun un "Sí" real.

---

## Anexos

### 1. Cómo trabajar con el docker compose

Hay dos formas de levantar el proyecto y conviene elegir según lo que estés haciendo:

**Desarrollando**: solo la base de datos en Docker, y el core y el cerebro en local, para depurar y ver los cambios al momento:

```bash
docker compose up -d db
```

Luego arrancas el core y el cerebro desde los IDES / terminal. (`uv run ringo-brain`)

**Probando todo junto**, como quedará en el servidor.

```bash
docker compose up -d --build
```

`--build` fuerza a reconstruir las imágenes con el código actual. Sin él, Compose reutiliza las imágenes que ya existen y podrías estar ejecutando una versión vieja.

Nunca tengas las dos versiones a la vez: el puerto 8080 chocaría, y Telegram daría el `409 Conflict` por los dos bots haciendo polling. Parar los contenedores del core y el cerebro sin tocar la base de datos:

```bash
docker compose stop core brain
```

**Parar todo**

```bash
docker compose stop
```

**Parar todo y borrar los contenedores**

```bash
docker compose down
```
