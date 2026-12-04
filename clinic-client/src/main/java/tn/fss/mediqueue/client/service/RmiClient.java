package tn.fss.mediqueue.client.service;

import java.util.Hashtable;

import javax.naming.Context;
import javax.naming.InitialContext;
import javax.naming.NamingException;

import tn.fss.mediqueue.common.remote.ClinicService;

/** Résout la référence distante via le fournisseur JNDI du registre RMI. */
public final class RmiClient {
    private RmiClient() {
    }

    public static ClinicService connect() throws NamingException {
        Hashtable<String, String> environment = new Hashtable<>();
        environment.put(Context.INITIAL_CONTEXT_FACTORY, "com.sun.jndi.rmi.registry.RegistryContextFactory");
        environment.put(Context.PROVIDER_URL, System.getProperty("mediqueue.rmi.url",
                "rmi://127.0.0.1:" + ClinicService.REGISTRY_PORT));
        Context context = new InitialContext(environment);
        try {
            return (ClinicService) context.lookup(ClinicService.BINDING_NAME);
        } finally {
            context.close();
        }
    }
}
