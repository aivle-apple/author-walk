package com.aivle.bookapp.config;

import com.aivle.bookapp.auth.AuthInterceptor;
import com.aivle.bookapp.auth.LoginTokenArgumentResolver;
import com.aivle.bookapp.auth.LoginUserArgumentResolver;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.CacheControl;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.config.annotation.CorsRegistry;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

@Slf4j
@Configuration
public class WebConfig implements WebMvcConfigurer { // Spring MVC 설정 변경 인터페이스

    // 허가된 Origin 목록
    private final String[] allowedOrigins;

    // 표지 이미지를 저장할 폴더 (절대 경로)
    private final Path coversDir;

    // 인증 인터셉터
    private final AuthInterceptor authInterceptor;

    // 표지 주소 : /covers/{uuid v4}/original.png 또는 thumbnail.webp 만 허용
    // 향후 다른 경로 및 다른 파일 허용이 필요할 경우 이 곳을 수정해야 합니다.
    private static final String COVER_PATTERN =
            "/covers/{uuid:[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}}"
                    + "/{file:original\\.png|thumbnail\\.webp}";


    /**
     * {@code backend/src/main/resources/application.yaml} 에서 적어놨던 {@code app.cors.allowed-origins} 를 읽어옵니다.
     * <p>
     * {@code "주소1,주소2"} 와 같이 쉼표로 입력된 문자열을 Spring이 알아서 배열로 넣어줍니다.
     * <p>
     * 왜 여기는 Lombok의 {@code @RequiredArgsConstructor} 를 안쓰는가? ->
     * lombok이 만드는 생성자 매개변수는 {@code @Value}가 복사되지 않아서 Spring이 String[] 타입 Bean을 찾지 못하여 서버 시작이 실패
     *
     * @param allowedOrigins 허가된 Origin 목록 (주소 또는 {@code https://author-walk-*-팀이름.vercel.app} 같은 패턴)
     * @param coversDir 정적 서빙을 진행할 디렉토리 경로
     * @param authInterceptor 인증 인터셉터 (@Value로 Bean 주입이 안되므로 생성자에서 직접 주입)
     */
    public WebConfig(@Value("${app.cors.allowed-origins}") String[] allowedOrigins,
                     @Value("${app.covers.dir}") Path coversDir,
                     AuthInterceptor authInterceptor) {
        this.allowedOrigins = allowedOrigins;
        this.coversDir = coversDir.toAbsolutePath().normalize(); // 실행 위치 기준으로 절대 경로 보관
        this.authInterceptor = authInterceptor;

    }


    @Override
    public void addCorsMappings(CorsRegistry registry) {

        // 어떤 경로에 CORS를 적용할 것인가? -> /** : 모든 엔드포인트 경로에 적용
        registry.addMapping("/**")

                // 어떤 주소패턴을 허용할 것인가? -> 생성자에서 초기화 해주었던 allowedOrigins 주소들
                .allowedOriginPatterns(allowedOrigins)

                // 어떤 method 를 허용할 것인가? -> GET ~ DELETE,
                // 그리고 PATCH, DELETE, JSON 요청 전에 문 두드리는 용도인 OPTIONS,
                // HEAD를 추가합니다.
                .allowedMethods("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS", "HEAD")

                // 프론트가 보내는 요청헤더 모두 허용 (Content-Type, Authorization 등)
                .allowedHeaders("*")

                // 브라우저가 해당 정보를 1시간 동안 기억해서 같은 요청에는
                // 다시 검토요청(OPTIONS)을 보내지 않게 합니다.
                .maxAge(3600);
    }


    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry){

        // 정규식에 맞는 표지 주소만 파일로 응답
        registry.addResourceHandler(COVER_PATTERN)
                // 어디에서 파일을 찾을 것인가? -> 생성자에서 정한 표지 폴더 (coversDir)
                .addResourceLocations(coversDir.toUri().toString())
                // 브라우저와 CDN 이 1년 동안 다시 묻지 않고 재사용 (캐싱 정책)
                .setCacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable());
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new HandlerInterceptor() {

            // 표지 응답에 nosniff 헤더 추가 -> 브라우저가 파일 내용으로 형식을 추측하지 않게
            // png, webp 파일에 html 이나 script 가 섞여 있어도 브라우저가 그것으로 해석하지 않도록
            @Override
            public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
                response.setHeader("X-Content-Type-Options", "nosniff");
                return true; // true : 다음 단계 (리소스 핸들러) 로 계속 진행
            }
        }).addPathPatterns("/covers/**"); // covers/ 아래 리소스 경로만 위 규칙을 적용

        // 인증 인터셉터 등록
        registry.addInterceptor(authInterceptor)
                .addPathPatterns("/**") // 모든 경로에 적용
                .excludePathPatterns("/covers/**"); // 단, covers/ 아래 리소스 경로는 제외
        // (로그인과 무관한 정적 파일이라 토큰 검증, 회원 조회 생략)
    }

    // @LoginUser String id, @LoginToken String tokenHash 를 위한 ArgumentResolvers 등록
    @Override
    public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers){
        resolvers.add(new LoginUserArgumentResolver());   // @LoginUser 매개변수 채우기
        resolvers.add(new LoginTokenArgumentResolver());  // @LoginToken 매개변수 채우기 (로그아웃)
    }



}
