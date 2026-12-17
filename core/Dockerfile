# ---------- Etapa de build: compilar el proyecto a jar ----------
FROM eclipse-temurin:21-jdk AS build
WORKDIR /app

# Copiar solo el wrapper de Maven y el pom primero, para que la descarga de dependencias estén cacheadas
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
# Eliminar los saltos de línea de Windows y hacer ejecutable el envoltorio
RUN sed -i 's/\r$//' mvnw && chmod +x mvnw
RUN ./mvnw dependency:go-offline -B

# Copiar el codigo fuente y hacer build del jar (los tests corren fuera de Docker)
COPY src/ src/
RUN ./mvnw package -DskipTests -B

# ---------- Etapa de runtime: solo el JRE y el jar ----------
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/target/*.jar app.jar

EXPOSE 8080
ENTRYPOINT [ "java", "-jar", "app.jar" ]