package com.example.triplesweb.service;

import jakarta.servlet.ServletException;
import org.apache.catalina.connector.Request;
import org.apache.catalina.connector.Response;
import org.apache.catalina.valves.ValveBase;
import org.apache.coyote.ActionCode;
import org.springframework.boot.web.embedded.tomcat.TomcatServletWebServerFactory;
import org.springframework.boot.web.server.WebServerFactoryCustomizer;
import org.springframework.stereotype.Component;

import java.io.IOException;

@Component
class ObjektDownloadConnection implements WebServerFactoryCustomizer<TomcatServletWebServerFactory> {
    static final String ABORT = ObjektDownloadConnection.class.getName() + ".abort";

    @Override
    public void customize(TomcatServletWebServerFactory factory) {
        factory.addContextValves(valve());
    }

    static ValveBase valve() {
        return new ValveBase(true) {
            @Override
            public void invoke(Request request, Response response) throws IOException, ServletException {
                // AsyncContext.complete() normally flushes remaining bytes, which can wait on a slow client.
                request.setAttribute(ABORT, (Runnable) () -> response.getCoyoteResponse().action(
                        ActionCode.CLOSE_NOW, new IOException("Objekt download aborted")));
                getNext().invoke(request, response);
            }
        };
    }
}
