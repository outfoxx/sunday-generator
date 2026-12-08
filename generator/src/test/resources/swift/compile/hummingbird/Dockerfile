FROM swift:6.4.2

# The shared HTTP behavior probes run alongside each generated listener.
RUN apt-get update \
    && apt-get install -y --no-install-recommends python3 \
    && rm -rf /var/lib/apt/lists/*
