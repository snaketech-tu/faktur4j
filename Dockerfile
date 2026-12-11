# syntax=docker/dockerfile:1
# The faktur4j command line tool and REST server, with Ghostscript for the optional conversion of
# ordinary PDF files to PDF/A.
#
# Build the tool first, then the image:
#   ./gradlew :faktur4j-cli:installDist
#   docker build -t faktur4j .
#
# Without arguments the container runs the REST server on port 8080; set FAKTUR4J_TOKEN to have
# it ask callers for a token (docs/rest-api.md). The server converts the PDFs of callers with
# Ghostscript only with FAKTUR4J_ALLOW_CONVERT=true, as Ghostscript then reads untrusted files; the
# tool itself converts files it is given with --convert-pdf. Any other command of the tool
# works as well, for example:
#   docker run --rm -v "$PWD:/work" faktur4j create /work/invoice.json -o /work/invoice.xml
#
# The weekly workflow "Image refresh" rebuilds the newest release with the latest security updates
# of the system packages, and fails when the image has a fixable high or critical vulnerability.
#
# The layers go from the one that changes least to the one that changes most, so that a change to
# faktur4j itself rebuilds only the last, small layers: the system packages, then the third-party
# libraries (they change only with a dependency update), then faktur4j's own jars, then the start
# scripts and documents (the scripts name the jars, so they change with every version).
# COPY --exclude needs the Dockerfile syntax 1.19 or later, hence the syntax line above.
#
# Neither the base image nor the packages are pinned, on purpose. The tag 21-jre-noble stays on Java
# 21 and Ubuntu 24.04 but moves with their security releases, and the weekly refresh exists to take
# them: a digest pinned here would hold every refresh at the old Java until someone moves it by hand.
# Ubuntu's archive keeps only the newest update of a package, so a pinned Ghostscript would
# break the build with its next security update. What runs is fixed by the digest of each published
# image instead; pin that digest for a deployment that must not change.
#
# Ghostscript stays in the image although the REST server converts only with
# FAKTUR4J_ALLOW_CONVERT=true: the tool uses it for --convert-pdf, and the refresh rebuilds older
# releases with this Dockerfile, whose smoke tests convert. It is the package of Ubuntu, under the AGPL.
FROM eclipse-temurin:21-jre-noble

# The base image is often behind Ubuntu's security updates, so the system packages are upgraded
# here. A different APT_REFRESH (the release and the weekly rebuild pass the date) makes the build
# run this step again instead of taking it from the layer cache; every RUN after an ARG sees it.
ARG APT_REFRESH=none
RUN apt-get update \
    && apt-get upgrade -y \
    && apt-get install -y --no-install-recommends ghostscript \
    && rm -rf /var/lib/apt/lists/* \
    && useradd --system --uid 10001 --no-create-home faktur4j

ARG DIST=faktur4j-cli/build/install/faktur4j

COPY --link --exclude=faktur4j-*.jar ${DIST}/lib/ /opt/faktur4j/lib/
COPY --link ${DIST}/lib/faktur4j-*.jar /opt/faktur4j/lib/
COPY --link --exclude=lib ${DIST}/ /opt/faktur4j/

USER 10001
EXPOSE 8080
ENTRYPOINT ["/opt/faktur4j/bin/faktur4j"]
CMD ["serve", "--host", "0.0.0.0", "--port", "8080"]
