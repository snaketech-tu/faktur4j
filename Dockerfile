# The faktur4j command line tool and REST server, with Ghostscript for the optional conversion of
# ordinary PDF files to PDF/A.
#
# Build the tool first, then the image:
#   ./gradlew :faktur4j-cli:installDist
#   docker build -t faktur4j .
#
# Without arguments the container runs the REST server on port 8080. Any other command of the tool
# works as well, for example:
#   docker run --rm -v "$PWD:/work" faktur4j create /work/invoice.json -o /work/invoice.xml
FROM eclipse-temurin:21-jre-noble

RUN apt-get update \
    && apt-get install -y --no-install-recommends ghostscript \
    && rm -rf /var/lib/apt/lists/* \
    && useradd --system --uid 10001 --no-create-home faktur4j

COPY faktur4j-cli/build/install/faktur4j /opt/faktur4j

USER 10001
EXPOSE 8080
ENTRYPOINT ["/opt/faktur4j/bin/faktur4j"]
CMD ["serve", "--host", "0.0.0.0", "--port", "8080"]
