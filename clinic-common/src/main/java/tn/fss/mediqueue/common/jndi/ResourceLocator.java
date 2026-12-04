package tn.fss.mediqueue.common.jndi;

import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

import javax.jms.ConnectionFactory;
import javax.jms.Topic;
import javax.naming.Context;
import javax.naming.InitialContext;
import javax.naming.NamingException;

import tn.fss.mediqueue.common.jms.ClinicTopic;

/** Charge les réglages JMS livrés avec le projet et les éventuelles surcharges externes. */
public final class ResourceLocator implements AutoCloseable {
    private final Properties configuration = new Properties();
    private final Context context;

    public ResourceLocator() throws IOException, NamingException {
        try (InputStream input = ResourceLocator.class.getResourceAsStream("/jndi.properties")) {
            if (input == null) {
                throw new IOException("Ressource jndi.properties introuvable.");
            }
            configuration.load(input);
        }
        String external = System.getProperty("mediqueue.jndi.config");
        if (external != null) {
            try (InputStream input = new FileInputStream(external)) {
                configuration.load(input);
            }
        }
        context = new InitialContext(configuration);
    }

    public String property(String key) {
        return configuration.getProperty(key);
    }

    public ConnectionFactory connectionFactory() throws NamingException {
        return (ConnectionFactory) context.lookup("ConnectionFactory");
    }

    public Topic topic(ClinicTopic topic) throws NamingException {
        return (Topic) context.lookup(topic.getJndiName());
    }

    @Override
    public void close() throws NamingException {
        context.close();
    }
}
