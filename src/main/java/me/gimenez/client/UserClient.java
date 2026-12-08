package me.gimenez.client;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import me.gimenez.domain.dto.Response;
import me.gimenez.domain.dto.LoginRequest;
import me.gimenez.domain.dto.RegisterRequest;
import me.gimenez.domain.models.UserType;

import java.util.UUID;

@RequiredArgsConstructor
public class UserClient {
    private final Client client;
    private final ObjectMapper mapper;

    public Response login (String email, String password) {
        LoginRequest request = new LoginRequest(email, password);

        Response response = client.sendRequest("LOGIN", request);

        UserType currentUserType = mapper.convertValue(response.data(), UserType.class);

        return new Response(response.status(), response.message(), currentUserType);
    }

    public Response register (String email, String name, String password, UserType userType){
        RegisterRequest request = new RegisterRequest(email, name, password, userType);
        return client.sendRequest("REGISTER", request);
    }

}
