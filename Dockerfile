
FROM eclipse-temurin:21-jdk

WORKDIR /app

COPY lib/ ./lib/
COPY src/ ./src/

RUN mkdir -p out && javac -cp "lib/*" -d out src/*.java

EXPOSE 8080

CMD ["sh", "-c", "java -cp 'out:lib/*' UnifiedServer"]
