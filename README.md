# Vehicle Management System

This project uses a Java HTTP server for the vehicle API and a React + TypeScript frontend.

## Development

Open two terminals in this folder.

Terminal 1 — start the Java API:

```powershell
javac -d out hello.java VehicleServer.java
java -cp out hello
```

Terminal 2 — start the React app:

```powershell
Set-Location frontend
npm install
npm run dev
```

Open the local address printed by Vite (normally `http://localhost:5173`). The Vite development server forwards `/api` requests to the Java API on port `8080`.

## Run the built UI from Java

```powershell
Set-Location frontend
npm install
npm run build
Set-Location ..
javac -d out hello.java VehicleServer.java
java -cp out hello
```

Open `http://localhost:8080`. Vehicle data is held in memory and is cleared when the Java server stops.

The API supports `GET`, `POST`, `PUT`, and `DELETE` at `/api/vehicles`.

## Publish a public link with Render

The project includes a `Dockerfile` and `render.yaml` for deployment:

1. Create a **private** GitHub repository and upload this project folder.
2. In Render, choose **New → Blueprint**, connect that private repository, and deploy the `render.yaml` blueprint.
3. When the deployment finishes, open the `onrender.com` URL shown in the Render dashboard. That URL works from other devices over the internet.

The free Render service may sleep when idle. This prototype keeps vehicle data in memory, so data can be lost whenever the Java service restarts or redeploys. Use a persistent database before relying on it for important records.
