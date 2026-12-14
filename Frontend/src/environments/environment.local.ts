// Entorno LOCAL (Windows + XAMPP). Se usa con: ng build --configuration local --base-href /sitio/
// El API corre como servicio de Windows en el puerto 8082 de la misma maquina.
export const environment = {
  production: true,
  apiUrl: 'http://localhost:8082/api',
  authUrl: 'http://localhost:8082'
};
