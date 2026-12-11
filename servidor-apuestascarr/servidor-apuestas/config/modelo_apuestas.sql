-- Esquema compatible con SQLite y PostgreSQL.
-- Los identificadores se suministran explícitamente para evitar diferencias
-- entre los mecanismos de autoincremento de ambos motores.

CREATE TABLE apostadores (
    id INTEGER PRIMARY KEY,
    nombre VARCHAR(120) NOT NULL,
    correo VARCHAR(254) NOT NULL UNIQUE,
    saldo NUMERIC(12, 2) NOT NULL CHECK (saldo >= 0)
);

CREATE TABLE eventos (
    id INTEGER PRIMARY KEY,
    descripcion VARCHAR(200) NOT NULL,
    deporte VARCHAR(80) NOT NULL,
    resultado VARCHAR(120),
    estado VARCHAR(20) NOT NULL
        CHECK (estado IN ('ABIERTO', 'CERRADO', 'FINALIZADO'))
);

CREATE TABLE apuestas (
    id INTEGER PRIMARY KEY,
    apostador_id INTEGER NOT NULL,
    evento_id INTEGER NOT NULL,
    monto NUMERIC(12, 2) NOT NULL CHECK (monto > 0),
    cuota NUMERIC(8, 2) NOT NULL CHECK (cuota > 0),
    estado VARCHAR(20) NOT NULL
        CHECK (estado IN ('GANADA', 'PERDIDA', 'PENDIENTE')),
    ganancia NUMERIC(12, 2) NOT NULL DEFAULT 0 CHECK (ganancia >= 0),
    FOREIGN KEY (apostador_id) REFERENCES apostadores (id),
    FOREIGN KEY (evento_id) REFERENCES eventos (id)
);

INSERT INTO apostadores (id, nombre, correo, saldo) VALUES
    (1, 'Ana Torres', 'ana.torres@example.com', 250.00),
    (2, 'Luis Mendoza', 'luis.mendoza@example.com', 180.50),
    (3, 'Carla Ruiz', 'carla.ruiz@example.com', 320.00),
    (4, 'Diego Perez', 'diego.perez@example.com', 95.75);

INSERT INTO eventos (id, descripcion, deporte, resultado, estado) VALUES
    (1, 'Tigres vs Aguilas', 'Beisbol', 'Tigres', 'FINALIZADO'),
    (2, 'Halcones vs Leones', 'Baloncesto', NULL, 'ABIERTO'),
    (3, 'Roja FC vs Azul FC', 'Futbol', '1-0', 'FINALIZADO');

INSERT INTO apuestas (id, apostador_id, evento_id, monto, cuota, estado, ganancia) VALUES
    (1, 1, 1, 25.00, 2.00, 'GANADA', 50.00),
    (2, 2, 1, 15.00, 1.80, 'PERDIDA', 0.00),
    (3, 3, 2, 40.00, 2.50, 'PENDIENTE', 0.00),
    (4, 4, 3, 20.00, 3.00, 'GANADA', 60.00),
    (5, 1, 3, 10.00, 1.60, 'PERDIDA', 0.00),
    (6, 2, 2, 30.00, 2.10, 'PENDIENTE', 0.00);
