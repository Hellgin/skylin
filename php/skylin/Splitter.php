<?php
require_once "Component.php";
class Splitter extends Component
{
	private $groupLeft;
	private $groupRight;
	private $closedE = 'return false;';
	private $reverse = false;
	private $barStyle;
	private $width;
	
	public function __construct($name = null,$parentApp = null) 
	{
		parent::__construct();
		$this->groupLeft = new Group();
		$this->groupRight = new Group();
		$this->groupLeft->addClass('sky-splitter-pane');
		$this->groupRight->addClass('sky-splitter-pane');
	}
	
	function setClosedE($c)
	{
		$this->closedE  = Expression::toExpression($c);
		return $this;
	}
	
	function setClosed($c)
	{
		$this->closedE = Expression::flag($c);
		return $this;
	}
	
	function refreshState()
	{
		$this->refresh();//stub. Doing a full refresh of the splitter is complete overkill. Replace with proper class updates.
	}
	
	function toggle()
	{
		$this->setClosed(!$this->getClosed());
	}
	
	function getClosed()
	{
		return eval($this->closedE);
	}
	
	function render()
	{

		
		
		if (!$this->reverse)
		{
			/*
			$splitter = 'sky-splitter';
			$bar = 'sky-splitter_bar';
			$right = 'sky-splitter_right';
			$button = 'sky-splitter_button';
			if ($this->getClosed())
			{
				$splitter = $splitter.' sky-splitter_closed';
				$bar = $bar.' sky-splitter_bar_closed';
				$right = $right.' sky-splitter_right_closed';
				$button = $button.' sky-splitter_button_closed';
			}
			
			$id = $this->getFullId();
			return '<div class="'.$splitter.'" id="'.$id.'" '.$this->getStyleFull().'>
						<div class="sky-splitter_left">'.$this->groupLeft->renderInContext($this->getContext()).'</div>
						<div class="'.$bar.'" id="'.$id.'_bar">
							<div class = "'.$button.'" id="'.$id.'_button" style="background-image: url(skylin/images/splitter_arrow.png)"></div>
						</div>
						<div class="'.$right.'" id="'.$id.'_right">'.$this->groupRight->renderInContext($this->getContext()).'</div>
					</div>';
			*/
			
			
			 $right = 'sky-splitter_right'.$this->width;
			 $left = 'sky-splitter_left'.$this->width;
			 $bar = 'sky-splitter_bar'.$this->width;
			 $button = 'sky-splitter_button';
			 if ($this->getClosed())
			 {
			 	 $right = $right.' sky-splitter_right_closed';
			 	 $left = $left.' sky-splitter_left_closed';
				 $bar = $bar.' sky-splitter_bar_closed';
				 $button = $button.' sky-splitter_button_closed';
			 }
			
			 $id = $this->getFullId();
			 
			// no white space between the two sides: they are inline blocks that together take the whole width
			return '<div class="sky-new_splitter" id="'.$id.'">'
				.'<div class="'.$left.'" id="'.$id.'_left">'.$this->groupLeft->renderInContext($this->getContext()).'</div>'
				.'<div class="'.$bar.'" id="'.$id.'_bar" '.$this->barStyle.'>'
				.'<div class = "'.$button.'" id="'.$id.'_button" style="background-image: url(skylin/images/splitter_arrow.png)"></div>'
				.'</div>'
				.'<div class="'.$right.'" id="'.$id.'_right">'.$this->groupRight->renderInContext($this->getContext()).'</div>'
				.'</div>';
		}
		else
		{
			
			$splitter = 'sky-splitter_reverse';
			$bar = 'sky-splitter_bar_reverse'.$this->width;
			$left = 'sky-splitter_left_reverse'.$this->width;
			$button = 'sky-splitter_button_reverse';
			$right = 'sky-splitter_right_reverse'.$this->width;
			if ($this->getClosed())
			{
				$splitter = $splitter.' sky-splitter_closed_reverse';
				$bar = $bar.' sky-splitter_bar_closed_reverse';
				$left = $left.' sky-splitter_left_closed_reverse';
				$button = $button.' sky-splitter_button_closed_reverse';
				$right = $right.' sky-splitter_right_closed_reverse';
			}
			
			$id = $this->getFullId();
			return '<div class="'.$splitter.'" id="'.$id.'" '.$this->getStyleFull().'>
						<div class="'.$left.'" id="'.$id.'_left">'.$this->groupLeft->renderInContext($this->getContext()).'</div>
						<div class="'.$bar.'" id="'.$id.'_bar" '.$this->barStyle.'>
							<div class = "'.$button.'" id="'.$id.'_button_reverse" style="background-image: url(skylin/images/splitter_arrow.png)"></div>
						</div>
						<div class="'.$right.'" id="'.$id.'_right">'.$this->groupRight->renderInContext($this->getContext()).'</div>
					</div>';		
			
			//return $this->groupRight->renderInContext($this->getContext());			
		}
	}
	
	function getLeft()
	{
		return $this->groupLeft;
	}
	
	function getRight()
	{
		return $this->groupRight;
	}
	
	function reverse()
	{
		$this->reverse = true;
		return $this;
	}
	
	function setBarStyle($s)
	{
		$this->barStyle = 'style="'.$s.'"';
		return $this;
	}
	
	function setWidth($w)
	{
		$this->width = $w;
		return $this;
	}
}

if (isset($_POST['toggle'])) 
{
	require "InitRequest.php"; 
	$s = explode('x',$_POST['toggle'],5);
	//$s[3] not used yet.
	$splitter = Application::getApplication($s[1])->getComponent($s[2]);
	if ($splitter->getRendered())
	{
		$splitter->toggle();
	}
	//Response::info(Application::getApplication($s[1])->getComponent($s[2])->getFullId());
	Response::send();
}
?>