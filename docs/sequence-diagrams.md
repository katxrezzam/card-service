# Diagramas de secuencia — card-service

Requerimiento no funcional (Parte I): *"Elaborar diagramas de secuencia de cada microservicio."*

## Consumo con tarjeta de crédito

```mermaid
sequenceDiagram
    actor Cliente
    participant GW as api-gateway
    participant CardS as card-service
    participant Mongo as carddb

    Cliente->>GW: POST /cards/{id}/consumptions (Idempotency-Key)
    GW->>CardS: forward
    CardS->>Mongo: findByIdempotencyKey(key)
    Mongo-->>CardS: vacío
    CardS->>Mongo: findAndModify (usedAmount += amount, filtro: no supera creditLimit)
    alt supera el disponible
        Mongo-->>CardS: vacío (filtro no matchea)
        CardS-->>GW: 422 Unprocessable Entity
    else dentro del límite
        Mongo-->>CardS: tarjeta actualizada
        CardS->>Mongo: save(CardMovement CONSUMPTION)
        CardS-->>GW: 201 Created
    end
    GW-->>Cliente: respuesta
```

## Alta de tarjeta de débito (ownership + publicación a Kafka)

`card-service` no es un microservicio nuevo, pero es productor de `card.events` desde la
Entrega 2: `yanki-service` lo consume para su directorio local, porque él sí es nuevo y no puede
consultar tarjetas por REST.

```mermaid
sequenceDiagram
    actor Cliente
    participant GW as api-gateway
    participant CardS as card-service
    participant AS as account-service
    participant Mongo as carddb
    participant Kafka

    Cliente->>GW: POST /cards {cardType: DEBIT, accountId}
    GW->>CardS: forward
    CardS->>AS: GET /accounts/{accountId} (AccountClient, ownership)
    AS-->>CardS: Account (holders)
    alt customerId no es titular de la cuenta
        CardS-->>GW: 400 "la cuenta no pertenece al cliente"
    else mismo titular
        CardS->>Mongo: save(Card DEBIT)
        Mongo-->>CardS: tarjeta creada
        CardS->>Kafka: publish CardEvent CREATED (topic card.events)
        Note right of Kafka: best-effort - yanki-service lo consume<br/>para poder asociar un monedero a esta tarjeta
        CardS-->>GW: 201 Created
    end
    GW-->>Cliente: respuesta
```

## Compra con débito (Saga cross-servicio contra la cuenta real)

Mismo patrón de compensación que `credit-service`: si el retiro en `account-service` se aplicó
pero el registro local del consumo falla después, se compensa con un depósito de reversión.

```mermaid
sequenceDiagram
    actor Cliente
    participant GW as api-gateway
    participant CardS as card-service
    participant AS as account-service
    participant Mongo as carddb

    Cliente->>GW: POST /cards/{debitCardId}/consumptions
    GW->>CardS: forward
    CardS->>Mongo: findByIdempotencyKey(key)
    Mongo-->>CardS: vacío
    CardS->>AS: POST /accounts/{accountId}/withdrawals (AccountClient)
    alt fondos insuficientes en la cuenta real
        AS-->>CardS: 422
        CardS-->>GW: 422 (AccountDebitRejectedException)
    else retiro exitoso
        AS-->>CardS: 201 (retiro aplicado en la cuenta real)
        CardS->>Mongo: save(CardMovement CONSUMPTION)
        alt guardado local falla
            CardS->>AS: POST /accounts/{accountId}/deposits (compensación)
            AS-->>CardS: 201 (retiro revertido)
            CardS->>Mongo: save(MovementCompensation)
            CardS-->>GW: 500 (ya compensado)
        else guardado exitoso
            CardS-->>GW: 201 Created
        end
    end
    GW-->>Cliente: respuesta
```
