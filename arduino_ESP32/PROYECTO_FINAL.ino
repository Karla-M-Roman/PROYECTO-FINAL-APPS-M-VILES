#include "BluetoothSerial.h"
#include "DHT.h"

BluetoothSerial SerialBT;

// SENSORES
#define PIN_DHT    32
#define PIN_LUZ    34
#define PIN_SUELO  35
#define PIN_TRIG   33
#define PIN_ECHO   25

// LEDS RIEGO (Humedad de tierra)
#define LED_RIEGO_VERDE 14
#define LED_RIEGO_ROJO  13

// LEDS ILUMINACIÓN (Fotoresistencia)
#define LED_LUZ_VERDE   2
#define LED_LUZ_ROJO    4

// LEDS LLENADO (HC-SR04)
#define LED_AGUA_VERDE  16
#define LED_AGUA_ROJO   5

// CALIBRACIÓN HUMEDAD DE TIERRA (Ajusta con los valores del Monitor Serie)
const int VALOR_SECO   = 2850; // Número crudo en tierra seca
const int VALOR_MOJADO = 1300; // Número crudo en tierra mojada o agua

DHT dht(PIN_DHT, DHT22);
unsigned long ultimaLectura = 0;

void setup() {
  Serial.begin(115200);

  pinMode(PIN_TRIG, OUTPUT);
  pinMode(PIN_ECHO, INPUT);

  int leds[] = {
    LED_RIEGO_VERDE, LED_RIEGO_ROJO,
    LED_LUZ_VERDE,   LED_LUZ_ROJO,
    LED_AGUA_VERDE,  LED_AGUA_ROJO
  };
  for (int i = 0; i < 6; i++) {
    pinMode(leds[i], OUTPUT);
    digitalWrite(leds[i], LOW);
  }

  dht.begin();
  SerialBT.begin("ESP32_MOVILES");
  Serial.println("Vivero iniciado. Revisa las lecturas en tiempo real:");
}

int medirNivelAgua() {
  digitalWrite(PIN_TRIG, LOW);
  delayMicroseconds(2);
  digitalWrite(PIN_TRIG, HIGH);
  delayMicroseconds(10);
  digitalWrite(PIN_TRIG, LOW);

  long duracion = pulseIn(PIN_ECHO, HIGH, 30000);
  float distanciaCm = duracion * 0.034 / 2.0;

  float alturaTanque = 15.0; // Altura en cm del recipiente de maqueta
  if (distanciaCm <= 0 || distanciaCm > alturaTanque) return 0;
  int porcentaje = (int)(((alturaTanque - distanciaCm) / alturaTanque) * 100.0);
  return constrain(porcentaje, 0, 100);
}

void leerYEnviarSensores() {
  // 1. Humedad de suelo (GPIO 35)
  int rawSuelo = analogRead(PIN_SUELO);
  Serial.print("Raw Suelo (GPIO 35): ");
  Serial.println(rawSuelo);

  int humSuelo = map(rawSuelo, VALOR_SECO, VALOR_MOJADO, 0, 100);
  humSuelo = constrain(humSuelo, 0, 100);

  String estSuelo = "Ideal", camSuelo = "Ninguno";
  if (rawSuelo <= 50 || rawSuelo >= 4090) {
    humSuelo = 0;
    estSuelo = "Sin señal";
    camSuelo = "Revisar cable GPIO 35";
    digitalWrite(LED_RIEGO_VERDE, LOW);
    digitalWrite(LED_RIEGO_ROJO, HIGH);
  } else if (humSuelo < 35) {
    estSuelo = "Bajo";
    camSuelo = "Se activó riego";
    digitalWrite(LED_RIEGO_VERDE, LOW);
    digitalWrite(LED_RIEGO_ROJO, HIGH);
  } else if (humSuelo > 75) {
    estSuelo = "Exceso";
    camSuelo = "Pausa de riego";
    digitalWrite(LED_RIEGO_VERDE, LOW);
    digitalWrite(LED_RIEGO_ROJO, HIGH);
  } else {
    digitalWrite(LED_RIEGO_VERDE, HIGH);
    digitalWrite(LED_RIEGO_ROJO, LOW);
  }

  // 2. Temperatura y Humedad del aire (DHT22 en GPIO 32)
  float temp = dht.readTemperature();
  float humAire = dht.readHumidity();

  String strTemp, estTemp, camTemp;
  String strAire, estAire, camAire;

  if (isnan(temp) || isnan(humAire)) {
    Serial.println("ERROR DHT22: Sin respuesta en GPIO 32 (verifica +, out, -).");
    strTemp = "Error";
    estTemp = "Sin señal";
    camTemp = "Revisar DHT22";

    strAire = "Error";
    estAire = "Sin señal";
    camAire = "Revisar DHT22";
  } else {
    Serial.print("DHT22 -> Temp: ");
    Serial.print(temp);
    Serial.print(" C | Humedad aire: ");
    Serial.print(humAire);
    Serial.println(" %");

    strTemp = String(temp, 1) + " °C";
    estTemp = "Ideal";
    camTemp = "Ninguno";
    if (temp < 18.0) { estTemp = "Baja"; camTemp = "Se activa calefacción"; }
    else if (temp > 28.0) { estTemp = "Alta"; camTemp = "Se activa ventilación"; }

    strAire = String(humAire, 1) + " %";
    estAire = "Ideal";
    camAire = "Ninguno";
    if (humAire < 40.0) { estAire = "Seco"; camAire = "Se activa nebulizador"; }
    else if (humAire > 70.0) { estAire = "Húmedo"; camAire = "Se activa extracción"; }
  }

  // 3. Fotoresistencia LDR (GPIO 34)
  int rawLuz = analogRead(PIN_LUZ);
  int luz = map(rawLuz, 0, 4095, 0, 100);
  luz = constrain(luz, 0, 100);

  String estLuz = "Ideal", camLuz = "Ninguno";
  if (luz < 30) {
    estLuz = "Baja";
    camLuz = "Se enciende luz LED";
    digitalWrite(LED_LUZ_VERDE, LOW);
    digitalWrite(LED_LUZ_ROJO, HIGH);
  } else if (luz > 80) {
    estLuz = "Intensa";
    camLuz = "Se cierra malla sombra";
    digitalWrite(LED_LUZ_VERDE, LOW);
    digitalWrite(LED_LUZ_ROJO, HIGH);
  } else {
    digitalWrite(LED_LUZ_VERDE, HIGH);
    digitalWrite(LED_LUZ_ROJO, LOW);
  }

  // 4. Nivel de agua HC-SR04 (GPIO 33/25)
  int nivelAgua = medirNivelAgua();
  String estAgua = "Ideal", camAgua = "Ninguno";
  if (nivelAgua < 25) {
    estAgua = "Crítico";
    camAgua = "Alerta: rellenar tanque";
    digitalWrite(LED_AGUA_VERDE, LOW);
    digitalWrite(LED_AGUA_ROJO, HIGH);
  } else if (nivelAgua > 85) {
    estAgua = "Lleno";
    camAgua = "Válvula cerrada";
    digitalWrite(LED_AGUA_VERDE, LOW);
    digitalWrite(LED_AGUA_ROJO, HIGH);
  } else {
    digitalWrite(LED_AGUA_VERDE, HIGH);
    digitalWrite(LED_AGUA_ROJO, LOW);
  }

  // Construir JSON para Android
  String json = "{";
  json += "\"humedad_suelo\":\"" + String(humSuelo) + " %\",";
  json += "\"estado_suelo\":\"" + estSuelo + "\",";
  json += "\"cambio_suelo\":\"" + camSuelo + "\",";

  json += "\"temperatura\":\"" + strTemp + "\",";
  json += "\"estado_temp\":\"" + estTemp + "\",";
  json += "\"cambio_temp\":\"" + camTemp + "\",";

  json += "\"humedad_aire\":\"" + strAire + "\",";
  json += "\"estado_aire\":\"" + estAire + "\",";
  json += "\"cambio_aire\":\"" + camAire + "\",";

  json += "\"luz\":\"" + String(luz) + " %\",";
  json += "\"estado_luz\":\"" + estLuz + "\",";
  json += "\"cambio_luz\":\"" + camLuz + "\",";

  json += "\"nivel_agua\":\"" + String(nivelAgua) + " %\",";
  json += "\"estado_agua\":\"" + estAgua + "\",";
  json += "\"cambio_agua\":\"" + camAgua + "\"";
  json += "}";

  SerialBT.println(json);
}

void loop() {
  if (millis() - ultimaLectura >= 2000) {
    ultimaLectura = millis();
    leerYEnviarSensores();
  }
}