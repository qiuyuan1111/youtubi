package com.bilimini.config;

import com.bilimini.entity.User;
import com.bilimini.service.AuthService;
import org.springframework.core.MethodParameter;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

import java.util.Optional;

public class CurrentUserArgumentResolver implements HandlerMethodArgumentResolver {
    private final AuthService authService;

    public CurrentUserArgumentResolver(AuthService authService) {
        this.authService = authService;
    }

    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return parameter.hasParameterAnnotation(CurrentUser.class)
                && User.class.isAssignableFrom(parameter.getParameterType());
    }

    @Override
    public Object resolveArgument(MethodParameter parameter, ModelAndViewContainer mavContainer,
                                  NativeWebRequest webRequest, WebDataBinderFactory binderFactory) {
        CurrentUser annotation = parameter.getParameterAnnotation(CurrentUser.class);
        Optional<User> user = authService.optionalUser(webRequest.getHeader("Authorization"));
        if (user.isEmpty()) {
            if (annotation != null && annotation.required()) {
                throw new UnauthorizedException("请先登录");
            }
            return null;
        }
        if (annotation != null && annotation.admin() && !"ADMIN".equals(user.get().getRole())) {
            throw new ForbiddenException("需要管理员权限");
        }
        return user.get();
    }
}
