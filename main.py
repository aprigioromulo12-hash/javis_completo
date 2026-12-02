import html
import json
import os
import re
import ssl
import threading
import time
import urllib.error
import urllib.parse
import urllib.request
import webbrowser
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
    def __init__(self, data_dir='.', **kwargs):
        largura_aba = max(120, int(Window.width / 4.2))
        super().__init__(do_default_tab=False, tab_width=largura_aba, **kwargs)
        self.data_dir = data_dir
        self.sentinela_ativo = False
        self.arquivo_cofre = os.path.join(self.data_dir, 'cofre_javis.json')
        self.dados_cofre = self.carregar_cofre()

        # ================= ABA 1: RADAR & CALCULADORA =================
        aba_radar = TabbedPanelItem(text='RADAR')
        layout_radar = BoxLayout(orientation='vertical', padding=12, spacing=8)
        layout_radar.add_widget(Label(
            text='[b][color=00e5ff]J.A.V.I.S. — RADAR & REVENDA[/color][/b]',
            markup=True,
            size_hint_y=0.07
        ))

        self.input_busca = TextInput(
            hint_text='Produto (Ex: iphone 13, notebook)',
            multiline=False,
            size_hint_y=0.08
        )
        layout_radar.add_widget(self.input_busca)

        box_valores = BoxLayout(orientation='horizontal', spacing=6, size_hint_y=0.08)
        self.input_compra = TextInput(
            hint_text='Compra R$',
            multiline=False,
            input_filter='float'
        )
        self.input_extra = TextInput(
            hint_text='Frete/Reparo R$',
            multiline=False,
            input_filter='float'
        )
        self.input_margem = TextInput(
            hint_text='Lucro % (Ex: 25)',
            multiline=False,
            input_filter='float'
        )
        box_valores.add_widget(self.input_compra)
        box_valores.add_widget(self.input_extra)
        box_valores.add_widget(self.input_margem)
        layout_radar.add_widget(box_valores)

        box_acoes_radar = BoxLayout(orientation='horizontal', spacing=6, size_hint_y=0.09)
        btn_calc = Button(
            text='CALCULAR LUCRO',
            background_color=(0.1, 0.78, 0.45, 1),
            bold=True
        )
        btn_calc.bind(on_press=self.calcular_revenda)
        btn_buscar = Button(
            text='BUSCAR PREÇOS',
            background_color=(0, 0.65, 0.9, 1),
            bold=True
        )
        btn_buscar.bind(on_press=self.iniciar_varredura)
        box_acoes_radar.add_widget(btn_calc)
        box_acoes_radar.add_widget(btn_buscar)
        layout_radar.add_widget(box_acoes_radar)

        btn_abrir_nav = Button(
            text='ABRIR BUSCA NO NAVEGADOR (ML + OLX)',
            size_hint_y=0.08,
            background_color=(0.9, 0.55, 0.1, 1),
            bold=True
        )
        btn_abrir_nav.bind(on_press=self.abrir_navegador)
        layout_radar.add_widget(btn_abrir_nav)

        scroll_radar = ScrollView(size_hint_y=0.60)
        self.res_radar = Label(
            text='Digite o produto e o valor de compra para simular lucro ou buscar ofertas.',
            markup=False,
            size_hint_y=None,
            halign='left',
            valign='top'
        )
        self.res_radar.bind(width=lambda *x: setattr(self.res_radar, 'text_size', (self.res_radar.width, None)))
        self.res_radar.bind(texture_size=self.res_radar.setter('size'))
        scroll_radar.add_widget(self.res_radar)
        layout_radar.add_widget(scroll_radar)
        aba_radar.add_widget(layout_radar)
        self.add_widget(aba_radar)

        # ================= ABA 2: CÉREBRO IA =================
        aba_ia = TabbedPanelItem(text='IA')
        layout_ia = BoxLayout(orientation='vertical', padding=12, spacing=8)
        layout_ia.add_widget(Label(
            text='[b][color=00e5ff]CÉREBRO IA & ANÚNCIOS[/color][/b]',
            markup=True,
            size_hint_y=0.07
        ))

        self.api_key_input = TextInput(
            text=self.dados_cofre.get('gemini_key', ''),
            hint_text='Cole sua Chave API Google Gemini (salva local)',
            password=True,
            multiline=False,
            size_hint_y=0.08
        )
        layout_ia.add_widget(self.api_key_input)

        self.texto_ia_input = TextInput(
            hint_text='Cole os dados da oferta ou produto (estado, preço, defeitos)...',
            multiline=True,
            size_hint_y=0.22
        )
        layout_ia.add_widget(self.texto_ia_input)

        box_botoes_ia = BoxLayout(orientation='horizontal', spacing=8, size_hint_y=0.09)
        btn_analisar = Button(text='AVALIAR LUCRO', background_color=(0.1, 0.8, 0.4, 1), bold=True)
        btn_analisar.bind(on_press=lambda x: self.chamar_ia('analisar'))
        btn_anuncio = Button(text='CRIAR ANÚNCIO', background_color=(0.9, 0.5, 0.1, 1), bold=True)
        btn_anuncio.bind(on_press=lambda x: self.chamar_ia('anuncio'))
        box_botoes_ia.add_widget(btn_analisar)
        box_botoes_ia.add_widget(btn_anuncio)
        layout_ia.add_widget(box_botoes_ia)

        scroll_ia = ScrollView(size_hint_y=0.54)
        self.res_ia = Label(
            text='Aguardando dados para análise...',
            markup=False,
            size_hint_y=None,
            halign='left',
            valign='top'
        )
        self.res_ia.bind(width=lambda *x: setattr(self.res_ia, 'text_size', (self.res_ia.width, None)))
        self.res_ia.bind(texture_size=self.res_ia.setter('size'))
        scroll_ia.add_widget(self.res_ia)
        layout_ia.add_widget(scroll_ia)
        aba_ia.add_widget(layout_ia)
        self.add_widget(aba_ia)

        # ================= ABA 3: SENTINELA =================
        aba_sentinela = TabbedPanelItem(text='SENTINELA')
        layout_sent = BoxLayout(orientation='vertical', padding=12, spacing=8)
        layout_sent.add_widget(Label(
            text='[b][color=00e5ff]MODO SENTINELA (MONITOR)[/color][/b]',
            markup=True,
            size_hint_y=0.07
        ))

        self.alvo_sentinela = TextInput(
            hint_text='Produto para vigiar (Ex: ps5, notebook)',
            multiline=False,
            size_hint_y=0.08
        )
        layout_sent.add_widget(self.alvo_sentinela)

        self.preco_teto = TextInput(
            hint_text='Avisar se custar MENOS que (R$): Ex: 2500',
            multiline=False,
            input_filter='float',
            size_hint_y=0.08
        )
        layout_sent.add_widget(self.preco_teto)

        self.btn_toggle_sent = Button(
            text='ATIVAR SENTINELA',
            size_hint_y=0.09,
            background_color=(0.2, 0.7, 0.3, 1),
            bold=True
        )
        self.btn_toggle_sent.bind(on_press=self.alternar_sentinela)
        layout_sent.add_widget(self.btn_toggle_sent)

        scroll_sent = ScrollView(size_hint_y=0.68)
        self.log_sentinela = Label(
            text='Sentinela em repouso.',
            markup=False,
            size_hint_y=None,
            halign='left',
            valign='top'
        )
        self.log_sentinela.bind(width=lambda *x: setattr(self.log_sentinela, 'text_size', (self.log_sentinela.width, None)))
        self.log_sentinela.bind(texture_size=self.log_sentinela.setter('size'))
        scroll_sent.add_widget(self.log_sentinela)
        layout_sent.add_widget(scroll_sent)
        aba_sentinela.add_widget(layout_sent)
        self.add_widget(aba_sentinela)

        # ================= ABA 4: COFRE =================
        aba_cofre = TabbedPanelItem(text='COFRE')
        layout_cofre = BoxLayout(orientation='vertical', padding=12, spacing=8)
        self.lbl_saldo = Label(text=self.formatar_resumo_cofre(), markup=True, size_hint_y=0.14)
        layout_cofre.add_widget(self.lbl_saldo)

        self.desc_operacao = TextInput(
            hint_text='Descrição (Ex: Revenda Celular)',
            multiline=False,
            size_hint_y=0.08
        )
        layout_cofre.add_widget(self.desc_operacao)

        self.valor_operacao = TextInput(
            hint_text='Valor em R$ (Ex: 350.00)',
            multiline=False,
            input_filter='float',
            size_hint_y=0.08
        )
        layout_cofre.add_widget(self.valor_operacao)

        box_btn_cofre = BoxLayout(orientation='horizontal', spacing=6, size_hint_y=0.09)
        btn_add_lucro = Button(text='+ LUCRO', background_color=(0, 0.8, 0.3, 1), bold=True)
        btn_add_lucro.bind(on_press=lambda x: self.registrar_movimento('lucro'))
        btn_add_custo = Button(text='- GASTO', background_color=(0.8, 0.2, 0.2, 1), bold=True)
        btn_add_custo.bind(on_press=lambda x: self.registrar_movimento('custo'))
        btn_limpar = Button(text='LIMPAR', background_color=(0.3, 0.3, 0.35, 1), bold=True)
        btn_limpar.bind(on_press=self.limpar_cofre)
        box_btn_cofre.add_widget(btn_add_lucro)
        box_btn_cofre.add_widget(btn_add_custo)
        box_btn_cofre.add_widget(btn_limpar)
        layout_cofre.add_widget(box_btn_cofre)

        scroll_cofre = ScrollView(size_hint_y=0.61)
        self.historico_cofre = Label(
            text=self.formatar_historico(),
            markup=False,
            size_hint_y=None,
            halign='left',
            valign='top'
        )
        self.historico_cofre.bind(width=lambda *x: setattr(self.historico_cofre, 'text_size', (self.historico_cofre.width, None)))
        self.historico_cofre.bind(texture_size=self.historico_cofre.setter('size'))
        scroll_cofre.add_widget(self.historico_cofre)
        layout_cofre.add_widget(scroll_cofre)
        aba_cofre.add_widget(layout_cofre)
        self.add_widget(aba_cofre)

    # ================= FUNÇÕES RADAR & CALCULADORA =================
    def calcular_revenda(self, instance):
        termo = self.input_busca.text.strip() or 'Produto'
        compra = float(self.input_compra.text or 0)
        extra = float(self.input_extra.text or 0)
        margem = float(self.input_margem.text or 25)
        custo_total = compra + extra
        if custo_total <= 0:
            self.res_radar.text = 'Informe o valor de compra em R$ para calcular.'
            return

        venda_direta = custo_total * (1 + margem / 100.0)
        lucro_direto = venda_direta - custo_total
        venda_ml_classico = venda_direta / 0.88
        venda_ml_premium = venda_direta / 0.83

        self.res_radar.text = (
            f'SIMULADOR DE REVENDA: {termo}\n'
            f'--------------------------------\n'
            f'Custo total (Compra + Extra): R$ {custo_total:.2f}\n'
            f'Margem desejada: {margem:.0f}%\n\n'
            f'1) Venda Direta (WhatsApp / OLX / Pix):\n'
            f'   Preço ideal: R$ {venda_direta:.2f}\n'
            f'   Lucro líquido: +R$ {lucro_direto:.2f}\n\n'
            f'2) Para ganhar o mesmo no ML Clássico (~12% taxa):\n'
            f'   Anunciar por: R$ {venda_ml_classico:.2f}\n\n'
            f'3) Para ganhar o mesmo no ML Premium (~17% taxa):\n'
            f'   Anunciar por: R$ {venda_ml_premium:.2f}'
        )

    def abrir_navegador(self, instance):
        termo = self.input_busca.text.strip()
        if not termo:
            self.res_radar.text = 'Digite um produto para abrir no navegador.'
            return
        slug = urllib.parse.quote(termo.replace(' ', '-'))
        webbrowser.open(f'https://lista.mercadolivre.com.br/{slug}')
        self.res_radar.text = f'Abrindo ofertas de "{termo}" no navegador do celular...'

    def _ssl_context(self):
        try:
            import certifi
            return ssl.create_default_context(cafile=certifi.where())
        except Exception:
            return ssl.create_default_context()

    def _http_get(self, url, headers=None, timeout=12):
        req = urllib.request.Request(url, headers=headers or {})
        with urllib.request.urlopen(req, timeout=timeout, context=self._ssl_context()) as resp:
            return resp.status, resp.read().decode('utf-8', errors='ignore')

    def _http_post_json(self, url, payload, timeout=25):
        body = json.dumps(payload).encode('utf-8')
        req = urllib.request.Request(
            url,
            data=body,
            headers={'Content-Type': 'application/json; charset=UTF-8'},
            method='POST'
        )
        try:
            with urllib.request.urlopen(req, timeout=timeout, context=self._ssl_context()) as resp:
                return resp.status, json.loads(resp.read().decode('utf-8', errors='ignore'))
        except urllib.error.HTTPError as e:
            err_body = e.read().decode('utf-8', errors='ignore')
            try:
                return e.code, json.loads(err_body)
            except Exception:
                return e.code, {'error': {'message': f'Erro HTTP {e.code}'}}

    def buscar_precos_web(self, termo):
        headers = {
            'User-Agent': 'Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36',
            'Accept-Language': 'pt-BR,pt;q=0.9'
        }
        encontrados = []
        slug = urllib.parse.quote(termo.replace(' ', '-'))
        try:
            status, page = self._http_get(f'https://lista.mercadolivre.com.br/{slug}', headers=headers, timeout=12)
            if status == 200 and page:
                blocos = re.split(r'(?=class="(?:ui-search-layout__item|poly-card))', page)
                for bloco in blocos[1:15]:
                    m_tit = re.search(
                        r'class="(?:poly-component__title|ui-search-item__title)[^"]*"[^>]*>(.*?)</(?:a|h2|h3)>',
                        bloco,
                        re.S
                    )
                    m_pre = re.search(
                        r'class="andes-money-amount__fraction"[^>]*>([\d.]+)</span>',
                        bloco
                    )
                    if m_tit and m_pre:
                        nome = html.unescape(re.sub(r'<[^>]+>', '', m_tit.group(1))).strip()
                        num_txt = re.sub(r'[^\d]', '', m_pre.group(1))
                        if nome and num_txt:
                            encontrados.append((nome, float(num_txt)))
                            if len(encontrados) >= 10:
                                break
        except Exception:
            pass
        return encontrados

    def iniciar_varredura(self, instance):
        termo = self.input_busca.text.strip()
        margem = float(self.input_margem.text or 20)
        if not termo:
            self.res_radar.text = 'Digite um produto para buscar.'
            return
        self.res_radar.text = f'Varrendo ofertas para: {termo}...'
        threading.Thread(target=self.executar_scraping, args=(termo, margem), daemon=True).start()

    def executar_scraping(self, termo, margem_desejada):
        try:
            encontrados = self.buscar_precos_web(termo)
            if not encontrados:
                msg = (
                    f'O site bloqueou a leitura automática agora para "{termo}".\n\n'
                    'Toque no botão laranja "ABRIR BUSCA NO NAVEGADOR" acima para ver os anúncios reais '
                    'e use o botão verde "CALCULAR LUCRO" para simular a revenda.'
                )
                Clock.schedule_once(lambda dt: setattr(self.res_radar, 'text', msg))
                return

            precos = [v for _, v in encontrados]
            media = sum(precos) / len(precos)
            linhas = [f'MÉDIA ENCONTRADA: R$ {media:.2f}', '-' * 32]
            for nome, valor in encontrados:
                revenda = valor * (1 + margem_desejada / 100.0)
                lucro = revenda - valor
                tag = 'ABAIXO DA MÉDIA' if valor < media else 'Normal'
                linhas.append(
                    f'\n{nome[:55]}\n'
                    f'• Oferta: R$ {valor:.2f} ({tag})\n'
                    f'• Revenda (+{margem_desejada:.0f}%): R$ {revenda:.2f} | Lucro: +R$ {lucro:.2f}'
                )
            texto_final = '\n'.join(linhas)
            Clock.schedule_once(lambda dt: setattr(self.res_radar, 'text', texto_final))
        except Exception as e:
            Clock.schedule_once(lambda dt, err=str(e): setattr(self.res_radar, 'text', f'Erro na busca: {err}'))

    # ================= FUNÇÕES CÉREBRO IA (GEMINI) =================
    def chamar_ia(self, modo):
        api_key = self.api_key_input.text.strip()
        conteudo = self.texto_ia_input.text.strip()
        if not api_key or not conteudo:
            self.res_ia.text = 'Preencha sua Chave API do Google Gemini e os dados do produto.'
            return

        self.dados_cofre['gemini_key'] = api_key
        self.salvar_cofre()

        if modo == 'analisar':
            prompt = (
                'Você é um especialista em compra e revenda no Brasil (RJ). '
                'Analise esta oferta abaixo em português simples: diga se vale a pena revender, '
                'qual oferta máxima de compra oferecer, riscos a checar antes de pagar e faixa realista de revenda.\n\n'
                f'Dados: {conteudo}'
            )
        else:
            prompt = (
                'Crie um anúncio pronto para vender rápido no WhatsApp, OLX e Facebook Marketplace em português do Brasil. '
                'Entregue: 1 Título forte, 1 descrição curta e clara destacando benefícios e 1 chamada para ação.\n\n'
                f'Produto: {conteudo}'
            )

        self.res_ia.text = 'Consultando Gemini...'
        threading.Thread(target=self.executar_gemini, args=(api_key, prompt), daemon=True).start()

    def executar_gemini(self, api_key, prompt):
        try:
            payload = {'contents': [{'parts': [{'text': prompt}]}]}
            erro = 'Falha desconhecida'
            texto = ''
            for modelo in ('gemini-2.5-flash', 'gemini-3.1-flash-lite'):
                url = f'https://generativelanguage.googleapis.com/v1beta/models/{modelo}:generateContent?key={urllib.parse.quote(api_key)}'
                code, data = self._http_post_json(url, payload, timeout=25)
                if code == 200:
                    partes = data.get('candidates', [{}])[0].get('content', {}).get('parts', [])
                    texto = ''.join(p.get('text', '') for p in partes).replace('**', '').strip()
                    if texto:
                        break
                    erro = 'Resposta vazia'
                else:
                    erro = data.get('error', {}).get('message', f'Erro HTTP {code}')
                    if code in (401, 403):
                        break
            if not texto:
                Clock.schedule_once(lambda dt, m=erro: setattr(self.res_ia, 'text', f'Erro Gemini: {m}'))
                return
            Clock.schedule_once(lambda dt, t=texto: setattr(self.res_ia, 'text', t))
        except Exception as e:
            Clock.schedule_once(lambda dt, err=str(e): setattr(self.res_ia, 'text', f'Falha de conexão: {err}'))

    # ================= FUNÇÕES SENTINELA =================
    def alternar_sentinela(self, instance):
        if self.sentinela_ativo:
            self.sentinela_ativo = False
            self.btn_toggle_sent.text = 'ATIVAR SENTINELA'
            self.btn_toggle_sent.background_color = (0.2, 0.7, 0.3, 1)
            self.log_sentinela.text = 'Sentinela parado.\n' + self.log_sentinela.text
            return

        alvo = self.alvo_sentinela.text.strip()
        teto = float(self.preco_teto.text or 0)
        if not alvo or teto <= 0:
            self.log_sentinela.text = 'Informe o produto e o preço máximo em R$ antes de ativar.'
            return

        self.sentinela_ativo = True
        self.btn_toggle_sent.text = 'PARAR SENTINELA'
        self.btn_toggle_sent.background_color = (0.85, 0.25, 0.25, 1)
        self.log_sentinela.text = f'Vigiando "{alvo}" abaixo de R$ {teto:.2f}...\n'
        threading.Thread(target=self.loop_sentinela, args=(alvo, teto), daemon=True).start()

    def loop_sentinela(self, alvo, teto):
        while self.sentinela_ativo:
            hora = time.strftime('%H:%M:%S')
            encontrados = self.buscar_precos_web(alvo)
            if not encontrados:
                linha = f'[{hora}] Site bloqueou consulta automática agora.'
            else:
                baratos = [(n, v) for n, v in encontrados if v <= teto]
                if baratos:
                    baratos.sort(key=lambda x: x[1])
                    melhor_nome, melhor_val = baratos[0]
                    linha = f'[{hora}] ALERTA! Achou por R$ {melhor_val:.2f}: {melhor_nome[:40]}'
                else:
                    menor = min(v for _, v in encontrados)
                    linha = f'[{hora}] Menor achado: R$ {menor:.2f} (acima de R$ {teto:.2f})'

            Clock.schedule_once(lambda dt, l=linha: self._prepend_log_sentinela(l))
            for _ in range(30):
                if not self.sentinela_ativo:
                    return
                time.sleep(2)

    def _prepend_log_sentinela(self, linha):
        atual = self.log_sentinela.text
        linhas = [linha] + atual.splitlines()[:25]
        self.log_sentinela.text = '\n'.join(linhas)

    # ================= FUNÇÕES COFRE =================
    def carregar_cofre(self):
        if os.path.exists(self.arquivo_cofre):
            try:
                with open(self.arquivo_cofre, 'r', encoding='utf-8') as f:
                    data = json.load(f)
                    if isinstance(data, dict):
                        return data
            except Exception:
                pass
        return {'movimentos': [], 'gemini_key': ''}

    def salvar_cofre(self):
        try:
            os.makedirs(self.data_dir, exist_ok=True)
            with open(self.arquivo_cofre, 'w', encoding='utf-8') as f:
                json.dump(self.dados_cofre, f, ensure_ascii=False, indent=2)
        except Exception:
            pass

    def registrar_movimento(self, tipo):
        desc = self.desc_operacao.text.strip() or ('Lucro' if tipo == 'lucro' else 'Investimento')
        valor = float(self.valor_operacao.text or 0)
        if valor <= 0:
            return
        movs = self.dados_cofre.setdefault('movimentos', [])
        movs.insert(0, {
            'tipo': tipo,
            'desc': desc,
            'valor': valor,
            'data': time.strftime('%d/%m %H:%M')
        })
        self.dados_cofre['movimentos'] = movs[:100]
        self.salvar_cofre()
        self.desc_operacao.text = ''
        self.valor_operacao.text = ''
        self.lbl_saldo.text = self.formatar_resumo_cofre()
        self.historico_cofre.text = self.formatar_historico()

    def limpar_cofre(self, instance):
        self.dados_cofre['movimentos'] = []
        self.salvar_cofre()
        self.lbl_saldo.text = self.formatar_resumo_cofre()
        self.historico_cofre.text = self.formatar_historico()

    def formatar_resumo_cofre(self):
        movs = self.dados_cofre.get('movimentos', [])
        lucros = sum(m['valor'] for m in movs if m.get('tipo') == 'lucro')
        custos = sum(m['valor'] for m in movs if m.get('tipo') == 'custo')
        saldo = lucros - custos
        cor = '00ff88' if saldo >= 0 else 'ff5555'
        return (
            f'[b]SALDO LÍQUIDO: [color={cor}]R$ {saldo:.2f}[/color][/b]\n'
            f'[color=00ff88]Entradas: R$ {lucros:.2f}[/color]  |  '
            f'[color=ff7777]Saídas: R$ {custos:.2f}[/color]'
        )

    def formatar_historico(self):
        movs = self.dados_cofre.get('movimentos', [])
        if not movs:
            return 'Nenhum movimento registrado ainda.'
        linhas = []
        for m in movs:
            sinal = '+' if m.get('tipo') == 'lucro' else '-'
            linhas.append(f"[{m.get('data', '')}] {sinal} R$ {m.get('valor', 0):.2f} — {m.get('desc', '')}")
        return '\n'.join(linhas)


class JavisApp(App):
    title = 'JAVIS Full'

    def build(self):
        return JavisCompleto(data_dir=self.user_data_dir)


if __name__ == '__main__':
    JavisApp().run()
