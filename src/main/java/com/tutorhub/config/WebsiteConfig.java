package com.tutorhub.config;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.PathResourceResolver;

/**
 * Serves the built website next to the API, so a deployment has one address, needs no CORS and can use SameSite
 * cookies. Only active when {@code app.web-dir} is set, as in the Docker image; Vite serves the website in development.
 */
@Configuration
@ConditionalOnProperty("app.web-dir")
public class WebsiteConfig implements WebMvcConfigurer {

    private static final String INDEX = "index.html";

    private final String location;

    public WebsiteConfig(@Value("${app.web-dir}") Path directory) {
        this.location = directory.toUri().toString();
    }

    @Override
    public void addViewControllers(ViewControllerRegistry registry) {
        registry.addViewController("/").setViewName("forward:/" + INDEX);
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        // These file names contain a hash of the content, so they never change
        registry.addResourceHandler("/assets/**").addResourceLocations(location + "assets/")
                .setCacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable());
        registry.addResourceHandler("/**").addResourceLocations(location)
                .setCacheControl(CacheControl.noCache())
                .resourceChain(true).addResolver(new PageResolver());
    }

    /** Addresses like /classes/1 only exist in the browser: they all start with index.html. */
    private static class PageResolver extends PathResourceResolver {

        @Override
        protected Resource getResource(String path, Resource location) throws IOException {
            Resource file = super.getResource(path, location);
            return file != null || path.startsWith("api/") ? file : super.getResource(INDEX, location);
        }
    }
}
