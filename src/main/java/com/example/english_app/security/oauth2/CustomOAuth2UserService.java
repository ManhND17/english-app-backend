package com.example.english_app.security.oauth2;

import com.example.english_app.entity.user.User;
import lombok.RequiredArgsConstructor;
import org.springframework.security.oauth2.client.userinfo.DefaultOAuth2UserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Service;

import java.util.Map;

@Service
@RequiredArgsConstructor
public class CustomOAuth2UserService extends DefaultOAuth2UserService {

    private final OAuth2AccountService accountService;

    @Override
    public OAuth2User loadUser(OAuth2UserRequest request) {
        OAuth2User oAuth2User = super.loadUser(request);
        Map<String, Object> attributes = oAuth2User.getAttributes();
        OAuth2ClientType clientType = OAuth2ClientType.fromRegistrationIdOrLegacy(
                request.getClientRegistration().getRegistrationId());
        User user = accountService.resolve(clientType, attributes);
        return new CustomOAuth2User(user, attributes);
    }
}
