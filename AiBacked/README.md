# AI performance analysis service

Set `DEEPSEEK_API_KEY` as a system environment variable, then start the service:

```powershell
D:\Anaconda\envs\agent39\python.exe -m uvicorn app.main:app --host 127.0.0.1 --port 8091
```

The daily-report backend uses `http://127.0.0.1:8091` by default. No frontend configuration is needed.
