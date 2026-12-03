FROM python:3.12-slim
# Worker runs the same codebase as the API so the queue consumer and
# the API can never drift apart. Build context is the server/ root.
WORKDIR /app
ENV PYTHONDONTWRITEBYTECODE=1 PYTHONUNBUFFERED=1 PYTHONPATH=/app
COPY api/requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt
COPY api/ .
COPY worker/main.py /app/worker_main.py
CMD ["python", "worker_main.py"]
