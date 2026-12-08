package me.gimenez.client;

import com.fasterxml.jackson.databind.ObjectMapper;
import me.gimenez.domain.dto.Request;
import me.gimenez.domain.dto.Response;
import me.gimenez.server.exceptions.CommunicationErrorException;
import me.gimenez.server.exceptions.ServerUnavailableException;

import java.io.*;
import java.net.Socket;
import java.net.UnknownHostException;

public class Client implements AutoCloseable{
    private PrintWriter out;
    private BufferedReader in;
    private Socket socket;

    private final ObjectMapper mapper;

    private final String serverIp;
    private final int serverPort;

    public Client(ObjectMapper mapper) {
        this.mapper = mapper;
        this.serverIp = System.getenv().getOrDefault("SERVER_IP", "localhost");
        this.serverPort = Integer.parseInt(System.getenv().getOrDefault("SOCKET_PORT", "7071"));
        System.out.println("IP/Port: " + serverIp + ":" + serverPort);
    }

    public void connect(){
        try {
            this.socket = new Socket(serverIp, serverPort);
            this.socket.setSoTimeout(15000);

            out = new PrintWriter(socket.getOutputStream(), true);
            in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
        } catch (UnknownHostException e){
            throw new ServerUnavailableException("Não foi possível conectar ao servidor. Verifique se o servidor está disponível.");
        } catch (java.net.SocketTimeoutException e) {
            throw new CommunicationErrorException("O servidor não respondeu dentro de 15 segundos.");
        } catch (IOException e){
            throw new CommunicationErrorException("Falha ao abrir canais de comunicação com o servidor.");
        }
    }

    @Override
    public void close()  {
        try {
            if (out != null) out.close();
            if (in != null) in.close();
            if (socket != null) socket.close();
        } catch (IOException e) {
            throw new RuntimeException("Erro ao fechar conexões do cliente.", e);
        }
    }

    protected Response sendRequest(String type, Object data) {
        try {
            Request request = new Request(type, data);

            String json = mapper.writeValueAsString(request);

            out.println(json);

            String response = in.readLine();

            if (response == null){
                throw new ServerUnavailableException("O servidor fechou a conexão inesperadamente.");
            }

            return mapper.readValue(response, Response.class);
        } catch (IOException e) {
            throw new CommunicationErrorException("Falha na comunicação de rede com o servidor." + e);
        }
    }
}
