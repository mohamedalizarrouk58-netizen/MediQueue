package tn.fss.mediqueue.server.jndi;

import java.rmi.RemoteException;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.naming.Context;
import javax.naming.NamingException;

import org.apache.activemq.jndi.ReadOnlyContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import tn.fss.mediqueue.common.model.ClinicDepartment;
import tn.fss.mediqueue.common.model.User;
import tn.fss.mediqueue.server.dao.ClinicDao;

/** Annuaire JNDI local en lecture seule, construit à partir des données H2 au démarrage. */
public final class ClinicDirectory implements AutoCloseable {
    private static final Logger LOG = LoggerFactory.getLogger(ClinicDirectory.class);
    private final Context context;

    public ClinicDirectory(ClinicDao dao) throws SQLException {
        Map<String, Object> entries = new HashMap<>();
        List<ClinicDepartment> services = dao.departments();
        entries.put("clinic/services", services.toArray(new ClinicDepartment[0]));
        for (ClinicDepartment service : services) {
            List<User> doctors = dao.doctors(service.getId());
            entries.put("clinic/doctors/" + service.getId(), doctors.toArray(new User[0]));
        }
        context = new ReadOnlyContext(null, entries);
    }

    public List<ClinicDepartment> services() throws RemoteException {
        return lookup("clinic/services", ClinicDepartment[].class);
    }

    public List<User> doctors(long serviceId) throws RemoteException {
        return lookup("clinic/doctors/" + serviceId, User[].class);
    }

    private <T> List<T> lookup(String name, Class<T[]> type) throws RemoteException {
        try {
            return new ArrayList<>(Arrays.asList(type.cast(context.lookup(name))));
        } catch (NamingException exception) {
            LOG.error("Échec de consultation de l’annuaire JNDI.", exception);
            throw new RemoteException("L’annuaire clinique est indisponible.");
        }
    }

    @Override
    public void close() throws NamingException {
        context.close();
    }
}
