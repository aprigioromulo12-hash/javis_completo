import json
import os
import threading
import time
import requests
from bs4 import BeautifulSoup
from kivy.app import App
from kivy.clock import Clock
from kivy.core.window import Window
from kivy.uix.boxlayout import BoxLayout
from kivy.uix.button import Button
from kivy.uix.label import Label
from kivy.uix.scrollview import ScrollView
from kivy.uix.tabbedpanel import TabbedPanel, TabbedPanelItem
from kivy.uix.textinput import TextInput

Window.clearcolor = (0.05, 0.08, 0.12, 1)

class JavisCompleto(TabbedPanel):
    def __init__(self, **kwargs):
        super().__init__(do_default_tab=False, tab_width=180, **kwargs)
        self.sentinela_ativo = False
        self.arquivo_cofre = 'cofre_javis.json'
        self.dados_cofre = self.carregar_cofre()

        aba_radar = TabbedPanelItem(text='RADAR')
        layout_radar = BoxLayout(orientation='vertical', padding=12, spacing=8)
        layout_radar.add_widget(Label(text='[b][color=00e5ff]J.A.V.I.S. — RADAR DE OPORTUNIDADES[/color][/b]', markup=True, size_hint_y=0.08))
        self.input_busca = TextInput(hint_text='Ex: notebook gamer, iphone 14', multiline=False, size_hint_y=0.09)
        layout_radar.add_widget(self.input_busca)
        self.input_margem = TextInput(hint_text='Lucro desejado (%) Ex: 20', multiline=False, input_filter='float', size_hint_y=0.09)
        layout_radar.add_widget(self.input_margem)
        btn_buscar = Button(text='VARRER INTERNET AGORA', size_hint_y=0.1, background_color=(0, 0.7, 0.9, 1), bold=True)
        btn_buscar.bind(on_press=self.iniciar_varredura)
        layout_radar.add_widget(btn_buscar)
        scroll_radar = ScrollView(size_hint_y=0.64)
        self.res_radar = Label(text='Sistema online. Digite um alvo acima.', markup=True, size_hint_y=None, halign='left', valign='top')
        self.res_radar.bind(width=lambda *x: self.res_radar.setter('text_size')(self.res_radar, (self.res_radar.width, None)))
        self.res_radar.bind(texture_size=self.res_radar.setter('size'))
        scroll_radar.add_widget(self.res_radar)
        layout_radar.add_widget(scroll_radar)
        aba_radar.add_widget(layout_radar)
        self.add_widget(aba_radar)

        aba_ia = TabbedPanelItem(text='CÉREBRO IA')
        layout_ia = BoxLayout(orientation='vertical', padding=12, spacing=8)
        layout_ia.add_widget(Label(text='[b][color=00e5ff]INTELIGÊNCIA ARTIFICIAL & VENDAS[/color][/b]', markup=True, size_hint_y=0.08))
        self.api_key_input = TextInput(hint_text='Cole sua Chave API Google Gemini', password=True, multiline=False, size_hint_y=0.09)
        layout_ia.add_widget(self.api_key_input)
        self.texto_ia_input = TextInput(hint_text='Cole dados da oferta ou item para criar anúncio...', multiline=True, size_hint_y=0.22)
        layout_ia.add_widget(self.texto_ia_input)
        box_botoes_ia = BoxLayout(orientation='horizontal', spacing=8, size_hint_y=0.1)
        btn_analisar = Button(text='AVALIAR LUCRO', background_color=(0.1, 0.8, 0.4, 1), bold=True)
        btn_analisar.bind(on_press=lambda x: self.chamar_ia('analisar'))
        btn_anuncio = Button(text='CRIAR ANÚNCIO', background_color=(0.9, 0.5, 0.1, 1), bold=True)
        btn_anuncio.bind(on_press=lambda x: self.chamar_ia('anuncio'))
        box_botoes_ia.add_widget(btn_analisar)
        box_botoes_ia.add_widget(btn_anuncio)
        layout_ia.add_widget(box_botoes_ia)
        scroll_ia = ScrollView(size_hint_y=0.51)
        self.res_ia = Label(text='Aguardando dados para análise...', markup=True, size_hint_y=None, halign='left', valign='top')
        self.res_ia.bind(width=lambda *x: self.res_ia.setter('text_size')(self.res_ia, (self.res_ia.width, None)))
        self.res_ia.bind(texture_size=self.res_ia.setter('size'))
        scroll_ia.add_widget(self.res_ia)
        layout_ia.add_widget(scroll_ia)
        aba_ia.add_widget(layout_ia)
        self.add_widget(aba_ia)

        aba_sentinela = TabbedPanelItem(text='SENTINELA')
        layout_sent = BoxLayout(orientation='vertical', padding=12, spacing=8)
        layout_sent.add_widget(Label(text='[b][color=00e5ff]MODO SENTINELA 24/7[/color][/b]', markup=True, size_hint_y=0.08))
        self.alvo_sentinela = TextInput(hint_text='Produto para vigiar (Ex: ps5)', multiline=False, size_hint_y=0.09)
        layout_sent.add_widget(self.alvo_sentinela)
        self.preco_teto = TextInput(hint_text='Avisar se custar MENOS que (R$): Ex: 2500', multiline=False, input_filter='float', size_hint_y=0.09)
        layout_sent.add_widget(self.preco_teto)
        self.btn_toggle_sent = Button(text='ATIVAR SENTINELA', size_hint_y=0.1, background_color=(0.2, 0.7, 0.3, 1), bold=True)
        self.btn_toggle_sent.bind(on_press=self.alternar_sentinela)
        layout_sent.add_widget(self.btn_toggle_sent)
        scroll_sent = ScrollView(size_hint_y=0.64)
        self.log_sentinela = Label(text='Sentinela em repouso.', markup=True, size_hint_y=None, halign='left', valign='top')
        self.log_sentinela.bind(width=lambda *x: self.log_sentinela.setter('text_size')(self.log_sentinela, (self.log_sentinela.width, None)))
        self.log_sentinela.bind(texture_size=self.log_sentinela.setter('size'))
        scroll_sent.add_widget(self.log_sentinela)
        layout_sent.add_widget(scroll_sent)
        aba_sentinela.add_widget(layout_sent)
        self.add_widget(aba_sentinela)

        aba_cofre = TabbedPanelItem(text='COFRE')
        layout_cofre = BoxLayout(orientation='vertical', padding=12, spacing=8)
        self.lbl_saldo = Label(text=self.formatar_resumo_cofre(), markup=True, size_hint_y=0.15)
        layout_cofre.add_widget(self.lbl_saldo)
        self.desc_operacao = TextInput(hint_text='Descrição (Ex: Revenda Notebook)', multiline=False, size_hint_y=0.09)
        layout_cofre.add_widget(self.desc_operacao)
        self.valor_operacao = TextInput(hint_text='Valor em R$ (Ex: 350.00)', multiline=False, input_filter='float', size_hint_y=0.09)
        layout_cofre.add_widget(self.valor_operacao)
        box_btn_cofre = BoxLayout(orientation='horizontal', spacing=8, size_hint_y=0.1)
        btn_add_lucro = Button(text='+ LUCRO', background_color=(0, 0.8, 0.3, 1), bold=True)
        btn_add_lucro.bind(on_press=lambda x: self.registrar_movimento('lucro'))
        btn_add_custo = Button(text='- INVESTIMENTO', background_color=(0.8, 0.2, 0.2, 1), bold=True)
        btn_add_custo.bind(on_press=lambda x: self.registrar_movimento('custo'))
        box_btn_cofre.add_widget(btn_add_lucro)
        box_btn_cofre.add_widget(btn_add_custo)
        layout_cofre.add_widget(box_btn_cofre)
        scroll_cofre = ScrollView(size_hint_y=0.57)
        self.historico_cofre = Label(text=self.formatar_historico(), markup=True, size_hint_y=None, halign='left', valign='top')
        self.historico_cofre.bind(width=lambda *x: self.historico_cofre.setter('text_size')(self.historico_cofre, (self.historico_cofre.width, None)))
        self.historico_cofre.bind(texture_size=self.historico_cofre.setter('size'))
        scroll_cofre.add_widget(self.historico_cofre)
        layout_cofre.add_widget(scroll_cofre)
        aba_cofre.add_widget(layout_cofre)
        self.add_widget(aba_cofre)

    def iniciar_varredura(self, instance):
        termo = self.input_busca.text.strip()
        margem = float(self.input_margem.text or 15)
        if not termo:
            self.res_radar.text = '[color=ff5555]Digite um produto para buscar.[/color]'
            return
        self.res_radar.text = f'[color=00e5ff]J.A.V.I.S. varrendo ofertas para: {termo}...[/color]'
        threading.Thread(target=self.executar_scraping, args=(termo, margem), daemon=True).start()

    def executar_scraping(self, termo, margem_desejada):
        try:
            url = f'https://mercadolivre.com.br{termo.replace(" ", "-")}'
            headers = {'User-Agent': 'Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36'}
            resp = requests.get(url, headers=headers, timeout=12)
            soup = BeautifulSoup(resp.text, 'html.parser')
            itens = soup.find_all('li', class_='ui-search-layout__item')[:8]
            encontrados, precos = [], []
            for item in itens:
                titulo_tag = item.find('h2') or item.find('a')
                preco_tag = item.find('span', class_='andes-money-amount__fraction')
                if titulo_tag and preco_tag:
                    nome = titulo_tag.text.strip()
                    valor_str = preco_tag.text.strip().replace('.', '').replace(',', '.')
                    try:
                        valor = float(valor_str)
                        precos.append(valor)
                        encontrados.append((nome, valor))
                    except:
                        pass
            if not precos:
                Clock.schedule_once(lambda dt: setattr(self.res_radar, 'text', 'Nenhum dado retornado neste ciclo.'))
                return
            media_mercado = sum(precos) / len(precos)
            relatorio = f'[b]MÉDIA DE MERCADO: R$ {media_mercado:.2f}[/b]\n' + '=' * 30 + '\n\n'
            for nome, valor in encontrados:
                revenda = valor * (1 + (margem_desejada / 100))
                lucro = revenda - valor
                status = '[color=00ff88]ABAIXO DA MÉDIA[/color]' if valor < media_mercado else '[color=aaaaaa]Normal[/color]'
                relatorio += f'[b]{nome[:50]}...[/b]\n• Compra: R$ {valor:.2f} | {status}\n• Revenda (+{margem_desejada:.0f}%): R$ {revenda:.2f} (Lucro: +R$ {lucro:.2f})\n\n'
            Clock.schedule_once(lambda dt: setattr(self.res_radar, 'text', relatorio))
        except Exception as e:
            Clock.schedule_once(lambda dt: setattr(self.res_radar, 'text', f'Erro: {str(e)}'))

    def chamar_ia(self, modo):
        api_key = self.api_key_input.text.strip()
        conteudo = self.texto_ia_input.text.strip()
        if not api_key or not conteudo:
            self.res_ia.text = '[color=ff5555]Preencha a Chave API e o texto do produto.[/color]'

cat << 'EOF' > buildozer.spec
[app]
title = JAVIS Full
package.name = javisfull
package.domain = org.javis
source.dir = .
source.include_exts = py,png,jpg,kv,atlas,json
version = 1.0
requirements = python3,kivy,requests,beautifulsoup4,urllib3,certifi,charset-normalizer,idna
orientation = portrait
fullscreen = 0
android.permissions = INTERNET,WAKE_LOCK

[buildozer]
log_level = 2
warn_on_root = 1
