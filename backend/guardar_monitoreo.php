<?php
header("Content-Type: application/json");
require "conexion.php";

$datos = json_decode(file_get_contents("php://input"), true);
$usuario_id = $datos["usuario_id"] ?? 0;

if (!$usuario_id) {
    echo json_encode([
        "success" => false,
        "mensaje" => "Usuario no identificado"
    ]);
    exit;
}

try {
    $sql = "INSERT INTO monitoreo_vivero (
        usuario_id,
        humedad_suelo, estado_suelo, cambio_suelo,
        temperatura, estado_temp, cambio_temp,
        humedad_aire, estado_aire, cambio_aire,
        luz, estado_luz, cambio_luz,
        nivel_agua, estado_agua, cambio_agua
    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";

    $stmt = $conexion->prepare($sql);
    $stmt->execute([
        $usuario_id,
        $datos["humedad_suelo"] ?? "", $datos["estado_suelo"] ?? "", $datos["cambio_suelo"] ?? "",
        $datos["temperatura"] ?? "",   $datos["estado_temp"] ?? "",  $datos["cambio_temp"] ?? "",
        $datos["humedad_aire"] ?? "",  $datos["estado_aire"] ?? "",  $datos["cambio_aire"] ?? "",
        $datos["luz"] ?? "",           $datos["estado_luz"] ?? "",   $datos["cambio_luz"] ?? "",
        $datos["nivel_agua"] ?? "",    $datos["estado_agua"] ?? "",  $datos["cambio_agua"] ?? ""
    ]);

    echo json_encode([
        "success" => true,
        "mensaje" => "Monitoreo guardado correctamente en MySQL"
    ]);
} catch (PDOException $e) {
    echo json_encode([
        "success" => false,
        "mensaje" => "Error al guardar en base de datos"
    ]);
}
?>