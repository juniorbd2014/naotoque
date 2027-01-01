@echo off
rem Instala ou atualiza o NaoToque no celular conectado pelo cabo USB.
title Instalador do NaoToque
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0instalador\instalar.ps1" %*
