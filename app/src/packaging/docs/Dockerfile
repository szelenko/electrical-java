# Local image for :app:offlineDocs (the offline MkDocs build). Built once by :app:docsDockerImage with this folder as the
# build context and tagged with a hash of this file, requirements.lock and BASE; the build container then runs
# without network, as the invoking user, with the project mounted read-only.
ARG BASE
FROM ${BASE}
COPY requirements.lock /tmp/requirements.lock
RUN pip install --no-cache-dir --no-deps -r /tmp/requirements.lock && rm /tmp/requirements.lock
