# Local image for :app:windowsInstaller (makensis) and :app:appImage (appimagetool needs `file`).
# Built once by :app:packagingDockerImage and tagged with a hash of this file and BASE; the containers run
# without network, as the invoking user, with the project mounted read-only.
ARG BASE
FROM ${BASE}
RUN apt-get update -qq \
 && DEBIAN_FRONTEND=noninteractive apt-get install -y -qq --no-install-recommends nsis file \
 && rm -rf /var/lib/apt/lists/*
