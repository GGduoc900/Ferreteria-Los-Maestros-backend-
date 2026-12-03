package cl.ferreteria.proveedores.service;

import cl.ferreteria.proveedores.dto.ItemOrdenRequest;
import cl.ferreteria.proveedores.dto.OrdenCompraRequest;
import cl.ferreteria.proveedores.model.ItemOrdenCompra;
import cl.ferreteria.proveedores.model.OrdenCompra;
import cl.ferreteria.proveedores.repository.OrdenCompraRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Service
@Transactional(readOnly = true)
public class OrdenCompraService {
    private final OrdenCompraRepository repo;

    public OrdenCompraService(OrdenCompraRepository repo) {
        this.repo = repo;
    }

    @Transactional
    public OrdenCompra emitir(OrdenCompraRequest request) {
        OrdenCompra orden = new OrdenCompra();
        orden.setIdProveedor(request.idProveedor());
        orden.setEstado("EMITIDA");
        orden.setFecha(Instant.now());
        List<ItemOrdenCompra> items = new ArrayList<>();
        if (request.items() != null) {
            for (ItemOrdenRequest i : request.items()) {
                items.add(new ItemOrdenCompra(i.codigo(), i.cantidad(), i.costoUnitario()));
            }
        }
        orden.setItems(items);
        return repo.save(orden);
    }

    public List<OrdenCompra> listar() {
        return repo.findAll();
    }
}
